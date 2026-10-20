# Ajustes de molienda

El campo `grind` sigue siendo texto, compartido por shots, recetas, backups y sync.
Los ayudantes nuevos escriben prefijos estables: `Clicks: 18`, `Stepless: 12,5`
y `Macro/micro: 5 / E`. La notación de vueltas/dial/clics conserva `1.4.2`.
No cambia el esquema ni la versión del backup: clientes anteriores muestran estos
valores como texto y los conservan. Los valores antiguos no se reinterpretan.
Seleccionar un modo no modifica el dato hasta editar uno de sus controles.

Stepless permite anotar posiciones entre marcas o referencias personales. No
convierte marcas a micras ni a tamaños universales, y no exige un rango común
para todos los molinos. Libre cubre escalas con letras, vueltas parciales y
reguladores sin marcas. Tiempo de molienda y velocidad del motor no representan
la posición de las muelas y no se mezclan con este ajuste.

Referencias oficiales:
- HiBREW G5 Plus: https://www.hibrew.com/pt/products/hibrew-g5-plus-coffee-grinder-48mm-conical-burr-adjustable-timer-dual-speed-grinding
- Macro/micro: https://www.baratza.com/en-us/blog/product-guides/switching-grind-settings-with-confidence

## Perfil del molino y ajuste recordado

Cada molino puede guardar un modo de ajuste y una referencia de calibración opcionales. Los valores anteriores quedan sin perfil. El modo configura los controles cuando la molienda es genérica; una notación explícita del shot o receta tiene prioridad. La calibración es una nota, no convierte unidades ni cambia valores anteriores.

Nuevo shot ofrece aplicar el ajuste del último shot del mismo café y molino. Se usa el UUID del molino y se resuelve el café solo si nombre+tostador identifican un único café activo. No se mezclan homónimos. La sugerencia requiere un toque y nunca sobreescribe automáticamente recetas, repeticiones ni ediciones. No aparece al editar un shot. El historial sincronizado es la fuente de memoria, sin un segundo estado que pueda quedar desactualizado.

SQLite 21 (`20.sqm`) agrega columnas nullable; backup 16 guarda el perfil. Servidor y clientes validan modos conocidos y notas de hasta 1000 caracteres. Publicar servidor antes de clientes. Clientes anteriores deberán actualizarse para leer un backup 16. Los conflictos incluyen modo y calibración.
