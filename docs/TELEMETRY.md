# Uso anónimo y flag remoto

El Worker `coffee-dial-auth` recibe eventos de uso y publica un flag de configuración. No hay proveedor de analítica de terceros.

## Eventos

`POST /api/events` acepta solo `{ "name": "app_open" | "home_viewed" | "shot_saved" }`. Cualquier otro campo, incluido email o notas, se rechaza. El Durable Object `AdminDirectory` suma un recuento por nombre y día UTC. No guarda IP, email, subject ni contenido del diario.

La app envía `app_open` al abrir, `home_viewed` al mostrar Inicio y `shot_saved` después de guardar o editar un shot. Un fallo de red no bloquea el uso.

`GET /api/admin/analytics` muestra los recuentos al administrador.

## Flag `homeBeanPhoto`

Por defecto está apagado. `GET /api/config` es público y responde `{ "homeBeanPhoto": false }` si todavía no se cambió.

La taza de **Tu próxima extracción** queda siempre visible. Con el flag apagado, o si el café no tiene JPEG local, Inicio muestra solo la taza. Con el flag encendido y foto, muestra esa foto debajo de la taza.

Para cambiarlo sin publicar una app nueva:

1. En Cuenta → Panel Admin, usar el interruptor **Foto del café en inicio**.
2. O `POST /api/admin/config` con la credencial de administrador y `{ "homeBeanPhoto": true }` o `false`.
3. Mientras nadie haya guardado el flag, la variable del Worker `HOME_BEAN_PHOTO=true` también lo enciende. El valor guardado gana después del primer cambio.

El valor queda en `AdminDirectory`. Recargar la app alcanza para leerlo. Publicar primero `coffee-dial-auth` y después las apps.
