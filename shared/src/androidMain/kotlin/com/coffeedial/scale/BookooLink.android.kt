package com.coffeedial.scale

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.coffeedial.domain.BookooScale
import com.coffeedial.domain.BookooWeight
import com.coffeedial.domain.bookooCommand
import com.coffeedial.domain.decodeBookooWeight
import com.coffeedial.domain.isBookooScaleName
import java.util.UUID

internal var bookooAppContext: Context? = null
internal var bookooPermissionRequest: (((Boolean) -> Unit) -> Unit)? = null

fun installBookooLink(context: Context) {
    bookooAppContext = context.applicationContext
}

fun installBookooPermission(request: ((Boolean) -> Unit) -> Unit) {
    bookooPermissionRequest = request
}

fun bookooRuntimePermissions(): Array<String> = if (Build.VERSION.SDK_INT >= 31) {
    arrayOf(
        android.Manifest.permission.BLUETOOTH_SCAN,
        android.Manifest.permission.BLUETOOTH_CONNECT
    )
} else {
    arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION)
}

actual fun bookooLink(): BookooLink = AndroidBookooLink()

private class AndroidBookooLink : BookooLink {
    override val supported = true
    private val main = Handler(Looper.getMainLooper())
    private var listener: ((BookooLinkSnapshot) -> Unit)? = null
    private var session = 0
    private var status = BookooLinkStatus.Off
    private var name: String? = null
    private var weight: BookooWeight? = null
    private var gatt: BluetoothGatt? = null
    private var command: BluetoothGattCharacteristic? = null
    private var writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
    private var scanning = false
    private val writes = ArrayDeque<ByteArray>()
    private var writing = false
    private val timeout = Runnable {
        if (status == BookooLinkStatus.Scanning) {
            stopScan()
            emit(BookooLinkStatus.Missing)
        }
    }

    override fun open(onChange: (BookooLinkSnapshot) -> Unit) {
        shutdown(keepListener = true)
        listener = onChange
        val context = bookooAppContext ?: return emit(BookooLinkStatus.Unavailable)
        if (!context.permissionsGranted()) {
            val token = session
            val ask = bookooPermissionRequest ?: return emit(BookooLinkStatus.Denied)
            ask { granted ->
                if (token != session || listener == null) return@ask
                if (granted) startScan() else emit(BookooLinkStatus.Denied)
            }
            return
        }
        startScan()
    }

    override fun tare() = send(bookooCommand(BookooScale.TARE))
    override fun startTimer() = send(bookooCommand(BookooScale.START_TIMER))
    override fun stopTimer() = send(bookooCommand(BookooScale.STOP_TIMER))
    override fun resetTimer() = send(bookooCommand(BookooScale.RESET_TIMER))

    override fun close() {
        shutdown(keepListener = false)
        emit(BookooLinkStatus.Off)
        listener = null
    }

    private fun send(bytes: ByteArray) {
        if (status != BookooLinkStatus.Live) return
        main.post {
            writes.addLast(bytes)
            drain()
        }
    }

    @SuppressLint("MissingPermission")
    private fun startScan() {
        val context = bookooAppContext ?: return emit(BookooLinkStatus.Unavailable)
        val adapter = context.bluetoothAdapter()
        val scanner = adapter?.bluetoothLeScanner
        if (adapter == null || !adapter.isEnabled || scanner == null) {
            emit(BookooLinkStatus.Unavailable)
            return
        }
        val token = session
        emit(BookooLinkStatus.Scanning)
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                if (token != session || status != BookooLinkStatus.Scanning) return
                val found = result.device.name ?: result.scanRecord?.deviceName ?: return
                if (!found.isBookooScaleName()) return
                stopScan()
                connect(result.device, found.trim(), token)
            }

            override fun onScanFailed(errorCode: Int) {
                if (token == session) emit(BookooLinkStatus.Lost)
            }
        }
        scanCallback = callback
        val settings = ScanSettings.Builder().setScanMode(
            ScanSettings.SCAN_MODE_LOW_LATENCY
        ).build()
        try {
            scanner.startScan(null, settings, callback)
            scanning = true
            main.postDelayed(timeout, SCAN_MS)
        } catch (_: SecurityException) {
            emit(BookooLinkStatus.Denied)
        }
    }

    @SuppressLint("MissingPermission")
    private fun connect(device: BluetoothDevice, foundName: String, token: Int) {
        val context = bookooAppContext ?: return emit(BookooLinkStatus.Unavailable)
        name = foundName
        emit(BookooLinkStatus.Connecting)
        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(
                gatt: BluetoothGatt,
                gattStatus: Int,
                newState: Int
            ) {
                if (token != session) return
                if (newState == BluetoothProfile.STATE_CONNECTED &&
                    gattStatus == BluetoothGatt.GATT_SUCCESS
                ) {
                    gatt.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    emit(BookooLinkStatus.Lost)
                    shutdown(keepListener = true)
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, gattStatus: Int) {
                if (token != session) return
                if (gattStatus != BluetoothGatt.GATT_SUCCESS || !enableWeight(gatt)) {
                    emit(BookooLinkStatus.Lost)
                    shutdown(keepListener = true)
                }
            }

            override fun onDescriptorWrite(
                gatt: BluetoothGatt,
                descriptor: BluetoothGattDescriptor,
                gattStatus: Int
            ) {
                if (token != session) return
                if (gattStatus == BluetoothGatt.GATT_SUCCESS) emit(BookooLinkStatus.Live)
            }

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray
            ) {
                accept(token, value)
            }

            @Deprecated("API 33 delivers the value separately")
            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic
            ) {
                if (Build.VERSION.SDK_INT < 33) {
                    @Suppress("DEPRECATION")
                    accept(token, characteristic.value ?: return)
                }
            }

            override fun onCharacteristicWrite(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                gattStatus: Int
            ) {
                writing = false
                drain()
            }
        }
        val link = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        if (token != session) link?.close() else gatt = link
    }

    @SuppressLint("MissingPermission")
    private fun enableWeight(gatt: BluetoothGatt): Boolean {
        val service =
            gatt.services.orEmpty().firstOrNull { it.uuid.matches(BookooScale.SERVICE) }
                ?: return false
        val weightChar = service.characteristics.orEmpty()
            .firstOrNull { it.uuid.matches(BookooScale.WEIGHT) } ?: return false
        command =
            service.characteristics.orEmpty().firstOrNull { it.uuid.matches(BookooScale.COMMAND) }
        val props = command?.properties ?: 0
        writeType = when {
            props and BluetoothGattCharacteristic.PROPERTY_WRITE != 0 ->
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT

            else -> BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        }
        if (!gatt.setCharacteristicNotification(weightChar, true)) return false
        val descriptor = weightChar.getDescriptor(CLIENT_CONFIG) ?: return false
        return if (Build.VERSION.SDK_INT >= 33) {
            gatt.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) ==
                BluetoothGatt.GATT_SUCCESS
        } else {
            @Suppress("DEPRECATION")
            descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            @Suppress("DEPRECATION")
            gatt.writeDescriptor(descriptor)
        }
    }

    private fun accept(token: Int, value: ByteArray) {
        if (token != session) return
        val decoded = value.decodeBookooWeight() ?: return
        weight = decoded
        if (status != BookooLinkStatus.Live) status = BookooLinkStatus.Live
        emit(BookooLinkStatus.Live)
    }

    @SuppressLint("MissingPermission")
    private fun drain() {
        if (writing) return
        val next = writes.removeFirstOrNull() ?: return
        val target = command ?: return
        val link = gatt ?: return
        target.writeType = writeType
        val started = if (Build.VERSION.SDK_INT >= 33) {
            link.writeCharacteristic(target, next, writeType) == BluetoothGatt.GATT_SUCCESS
        } else {
            @Suppress("DEPRECATION")
            target.value = next
            @Suppress("DEPRECATION")
            link.writeCharacteristic(target)
        }
        if (!started) return
        if (writeType ==
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        ) {
            drain()
        } else {
            writing = true
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopScan() {
        main.removeCallbacks(timeout)
        val callback = scanCallback ?: return
        scanCallback = null
        if (!scanning) return
        scanning = false
        try {
            bookooAppContext?.bluetoothAdapter()?.bluetoothLeScanner?.stopScan(callback)
        } catch (_: SecurityException) {
        }
    }

    @SuppressLint("MissingPermission")
    private fun shutdown(keepListener: Boolean) {
        session += 1
        stopScan()
        writes.clear()
        writing = false
        command = null
        weight = null
        name = null
        status = BookooLinkStatus.Off
        gatt?.let { link ->
            try {
                link.disconnect()
            } catch (_: SecurityException) {
            }
            link.close()
        }
        gatt = null
        if (!keepListener) listener = null
    }

    private fun emit(next: BookooLinkStatus) {
        status = next
        if (next != BookooLinkStatus.Live && next != BookooLinkStatus.Connecting) weight = null
        val snapshot = BookooLinkSnapshot(next, name, weight)
        main.post { listener?.invoke(snapshot) }
    }

    private var scanCallback: ScanCallback? = null

    private fun Context.permissionsGranted(): Boolean = bookooRuntimePermissions().all {
        checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    private fun Context.bluetoothAdapter(): BluetoothAdapter? =
        (getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private fun UUID.matches(canonical: String): Boolean =
        com.coffeedial.domain.bleUuidMatches(toString(), canonical)

    private companion object {
        const val SCAN_MS = 15_000L
        val CLIENT_CONFIG: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
