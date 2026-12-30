# Uso anónimo y flag remoto

El Worker `coffee-dial-auth` recibe eventos de uso y publica flags de configuración. No hay proveedor de analítica de terceros.

## Eventos

`POST /api/events` acepta `{ "name": "..." }` o `{ "name": "...", "variant": "A" | "B" | "C" }`. Cualquier otro campo, incluido email o notas, se rechaza. El Durable Object `AdminDirectory` suma un recuento por nombre, día UTC y variante. No guarda IP, email, subject ni contenido del diario.

Nombres aceptados:

- `app_open`: la app se abrió.
- `home_viewed`: se mostró Inicio.
- `track_viewed`, `improve_viewed`, `account_viewed`: se mostró un pilar.
- `history_viewed`, `beans_viewed`, `analysis_viewed`, `recipes_viewed`: se mostró esa pantalla.
- `timer_viewed`, `shot_form_viewed`, `shot_detail_viewed`: se mostró el timer, el formulario o el detalle.
- `assistant_viewed`, `tips_viewed`, `backup_viewed`: se mostró esa pantalla.
- `shot_started`: se empezó un shot nuevo, una preparación o una repetición.
- `timer_started`: se abrió el timer.
- `shot_saved`: se guardó o editó un shot.
- `recipe_saved`: se guardó una receta.

La app envía `app_open` al abrir, `home_viewed` al mostrar Inicio y `shot_saved` después de guardar o editar un shot. Un fallo de red no bloquea el uso.

`GET /api/admin/analytics` muestra al administrador los recuentos por evento, por día y por variante.

## Flag `usageVariant`

Por defecto es `null`. `GET /api/config` incluye `usageVariant`.

- `A`, `B` o `C`: todos los clientes mandan esa variante en cada evento.
- `split`: cada instalación elige A, B o C al azar, la guarda solo en el dispositivo y la manda en cada evento. Esa asignación no entra al backup ni al sync.
- `null`: los eventos salen sin variante.

Para cambiarlo sin publicar una app nueva: Cuenta → Panel Admin, o `POST /api/admin/config` con la credencial de administrador y `{ "usageVariant": "A" }`, `"B"`, `"C"`, `"split"` o `null`.

## Flag `homeBeanPhoto`

Por defecto está apagado. `GET /api/config` es público y responde `{ "homeBeanPhoto": false }` si todavía no se cambió.

La taza de **Tu próxima extracción** queda siempre visible. Con el flag apagado, o si el café no tiene JPEG local, Inicio muestra solo la taza. Con el flag encendido y foto, muestra esa foto abajo a la derecha de la tarjeta.

Para cambiarlo sin publicar una app nueva:

1. En Cuenta → Panel Admin, usar el interruptor **Foto del café en inicio**.
2. O `POST /api/admin/config` con la credencial de administrador y `{ "homeBeanPhoto": true }` o `false`.
3. Mientras nadie haya guardado el flag, la variable del Worker `HOME_BEAN_PHOTO=true` también lo enciende. El valor guardado gana después del primer cambio.

El valor queda en `AdminDirectory`. Recargar la app alcanza para leerlo. Publicar primero `coffee-dial-auth` y después las apps.
