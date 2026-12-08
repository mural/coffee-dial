package com.coffeedial.scale

import com.coffeedial.domain.BookooScale
import com.coffeedial.domain.BookooWeight
import com.coffeedial.domain.bleUuidMatches
import com.coffeedial.domain.bookooCommand
import com.coffeedial.domain.decodeBookooWeight
import com.coffeedial.domain.isBookooScaleName
import kotlin.time.TimeSource
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.CoreBluetooth.CBAdvertisementDataLocalNameKey
import platform.CoreBluetooth.CBCentralManager
import platform.CoreBluetooth.CBCentralManagerDelegateProtocol
import platform.CoreBluetooth.CBCharacteristic
import platform.CoreBluetooth.CBCharacteristicWriteWithResponse
import platform.CoreBluetooth.CBManagerStatePoweredOff
import platform.CoreBluetooth.CBManagerStatePoweredOn
import platform.CoreBluetooth.CBManagerStateUnauthorized
import platform.CoreBluetooth.CBPeripheral
import platform.CoreBluetooth.CBPeripheralDelegateProtocol
import platform.CoreBluetooth.CBService
import platform.CoreBluetooth.CBUUID
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSNumber
import platform.Foundation.dataWithBytes
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.NSObject
import platform.darwin.dispatch_after
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time
import platform.posix.memcpy

private const val SCAN_NS = 15L * 1_000_000_000L

private class IosBookooLink : BookooLink {
    private val ble = IosBookooBle()
    override val supported = true
    override fun open(onChange: (BookooLinkSnapshot) -> Unit) = ble.open(onChange)
    override fun tare() = ble.tare()
    override fun startTimer() = ble.startTimer()
    override fun stopTimer() = ble.stopTimer()
    override fun resetTimer() = ble.resetTimer()
    override fun close() = ble.close()
}

@OptIn(ExperimentalForeignApi::class)
private class IosBookooBle :
    NSObject(),
    CBCentralManagerDelegateProtocol,
    CBPeripheralDelegateProtocol {
    private var listener: ((BookooLinkSnapshot) -> Unit)? = null
    private var central: CBCentralManager? = null
    private var peripheral: CBPeripheral? = null
    private var command: CBCharacteristic? = null
    private var status = BookooLinkStatus.Off
    private var name: String? = null
    private var weight: BookooWeight? = null
    private var session = 0
    private var opened = false

    fun open(onChange: (BookooLinkSnapshot) -> Unit) {
        shutdown()
        listener = onChange
        opened = true
        emit(BookooLinkStatus.Scanning)
        val manager = central
        if (manager == null) {
            central = CBCentralManager(delegate = this, queue = null)
        } else {
            centralManagerDidUpdateState(manager)
        }
    }

    fun tare() = send(bookooCommand(BookooScale.TARE))
    fun startTimer() = send(bookooCommand(BookooScale.START_TIMER))
    fun stopTimer() = send(bookooCommand(BookooScale.STOP_TIMER))
    fun resetTimer() = send(bookooCommand(BookooScale.RESET_TIMER))

    fun close() {
        opened = false
        shutdown()
        emit(BookooLinkStatus.Off)
        listener = null
    }

    override fun centralManagerDidUpdateState(central: CBCentralManager) {
        if (!opened) return
        when (central.state) {
            CBManagerStatePoweredOn -> if (peripheral == null &&
                status != BookooLinkStatus.Live
            ) {
                scan(central)
            }

            CBManagerStateUnauthorized -> emit(BookooLinkStatus.Denied)

            CBManagerStatePoweredOff -> emit(BookooLinkStatus.Unavailable)

            else -> Unit
        }
    }

    override fun centralManager(
        central: CBCentralManager,
        didDiscoverPeripheral: CBPeripheral,
        advertisementData: Map<Any?, *>,
        RSSI: NSNumber
    ) {
        if (!opened || status != BookooLinkStatus.Scanning) return
        val advertised = advertisementData[CBAdvertisementDataLocalNameKey] as? String
        val found = didDiscoverPeripheral.name ?: advertised
        if (!found.isBookooScaleName()) return
        central.stopScan()
        name = found?.trim()
        peripheral = didDiscoverPeripheral
        didDiscoverPeripheral.delegate = this
        emit(BookooLinkStatus.Connecting)
        central.connectPeripheral(didDiscoverPeripheral, null)
    }

    override fun centralManager(central: CBCentralManager, didConnectPeripheral: CBPeripheral) {
        if (!opened || peripheral != didConnectPeripheral) return
        didConnectPeripheral.discoverServices(
            listOf(CBUUID.UUIDWithString(BookooScale.SERVICE))
        )
    }

    override fun peripheral(peripheral: CBPeripheral, didDiscoverServices: NSError?) {
        val service = peripheral.services.orEmpty().filterIsInstance<CBService>().firstOrNull {
            bleUuidMatches(it.UUID.UUIDString, BookooScale.SERVICE)
        } ?: return fail(BookooLinkStatus.Lost)
        peripheral.discoverCharacteristics(
            listOf(
                CBUUID.UUIDWithString(BookooScale.WEIGHT),
                CBUUID.UUIDWithString(BookooScale.COMMAND)
            ),
            service
        )
    }

    override fun peripheral(
        peripheral: CBPeripheral,
        didDiscoverCharacteristicsForService: CBService,
        error: NSError?
    ) {
        val chars = didDiscoverCharacteristicsForService.characteristics.orEmpty().filterIsInstance<CBCharacteristic>()
        val weightChar = chars.firstOrNull {
            bleUuidMatches(it.UUID.UUIDString, BookooScale.WEIGHT)
        }
        command = chars.firstOrNull { bleUuidMatches(it.UUID.UUIDString, BookooScale.COMMAND) }
        if (weightChar == null || command == null) return fail(BookooLinkStatus.Lost)
        peripheral.setNotifyValue(true, weightChar)
        emit(BookooLinkStatus.Live)
    }

    override fun peripheral(
        peripheral: CBPeripheral,
        didUpdateValueForCharacteristic: CBCharacteristic,
        error: NSError?
    ) {
        if (!bleUuidMatches(
                didUpdateValueForCharacteristic.UUID.UUIDString,
                BookooScale.WEIGHT
            )
        ) {
            return
        }
        val decoded =
            didUpdateValueForCharacteristic.value?.toBytes()?.decodeBookooWeight() ?: return
        lastPacket = monoMs()
        weight = decoded
        emit(BookooLinkStatus.Live)
    }

    private fun scan(manager: CBCentralManager) {
        if (!opened || manager.state != CBManagerStatePoweredOn) return
        emit(BookooLinkStatus.Scanning)
        manager.scanForPeripheralsWithServices(null, null)
        armWatch()
        val token = ++watch
        dispatch_after(dispatch_time(DISPATCH_TIME_NOW, SCAN_NS), dispatch_get_main_queue()) {
            if (token == watch && opened && status == BookooLinkStatus.Scanning) {
                central?.stopScan()
                emit(BookooLinkStatus.Missing)
            }
        }
    }

    private fun send(bytes: ByteArray) {
        val link = peripheral ?: return
        val target = command ?: return
        if (status != BookooLinkStatus.Live) return
        link.writeValue(bytes.toNsData(), target, CBCharacteristicWriteWithResponse)
    }

    private fun armWatch() {
        val token = ++packetWatch
        dispatch_after(
            dispatch_time(DISPATCH_TIME_NOW, 1_000_000_000L),
            dispatch_get_main_queue()
        ) {
            if (token != packetWatch || !opened) return@dispatch_after
            val now = monoMs()
            val stalled =
                status == BookooLinkStatus.Live && lastPacket != 0L && now - lastPacket > 3_000
            val hung = status == BookooLinkStatus.Connecting && now - phaseSince > 10_000
            if (stalled || hung) {
                fail(BookooLinkStatus.Lost)
            } else if (
                opened && (
                    status == BookooLinkStatus.Scanning ||
                        status == BookooLinkStatus.Connecting ||
                        status == BookooLinkStatus.Live
                    )
            ) {
                armWatch()
            }
        }
    }

    private fun fail(next: BookooLinkStatus) {
        val callback = listener
        shutdown()
        listener = callback
        opened = true
        emit(next)
    }

    private fun shutdown() {
        watch += 1
        central?.stopScan()
        peripheral?.let { device ->
            device.delegate = null
            central?.cancelPeripheralConnection(device)
        }
        peripheral = null
        command = null
        weight = null
        name = null
        status = BookooLinkStatus.Off
        session += 1
        packetWatch += 1
    }

    private fun emit(next: BookooLinkStatus) {
        if (next != status) phaseSince = monoMs()
        status = next
        if (next != BookooLinkStatus.Live && next != BookooLinkStatus.Connecting) weight = null
        val snapshot = BookooLinkSnapshot(next, name, weight)
        dispatch_async(dispatch_get_main_queue()) { listener?.invoke(snapshot) }
    }

    private var watch = 0
    private var packetWatch = 0
    private var lastPacket = 0L
    private var phaseSince = 0L
    private val clock = TimeSource.Monotonic.markNow()
    private fun monoMs(): Long = clock.elapsedNow().inWholeMilliseconds

    private fun NSData.toBytes(): ByteArray {
        val count = length.toInt()
        if (count <= 0) return ByteArray(0)
        val out = ByteArray(count)
        out.usePinned { pinned -> memcpy(pinned.addressOf(0), bytes, count.toULong()) }
        return out
    }

    private fun ByteArray.toNsData(): NSData = usePinned { pinned ->
        NSData.dataWithBytes(pinned.addressOf(0), size.toULong())
    }
}

actual fun bookooLink(): BookooLink = IosBookooLink()
