# Coffee Dial MCP

Servidor de solo lectura. Cada consulta lee la copia que el teléfono ya sincronizó y responde con la revisión de esa copia. No abre la base del teléfono y no escribe.

Cursor se conecta a `https://auth-coffee.muralooo.win/mcp`. La primera vez pide entrar con Google. La sesión que recibe puede leer el diario de esa cuenta. Sincronizar y cambiar datos sigue siendo de la app.

```json
{
  "mcpServers": {
    "coffee-dial": {
      "url": "https://auth-coffee.muralooo.win/mcp"
    }
  }
}
```

Si Cursor no muestra las herramientas, volvé a cargar la ventana y entrá desde Customize → MCPs.

El proceso local sigue disponible para las pruebas. `npm run login --prefix mcp` guarda una sesión en `~/.coffee-dial/session`, con permiso solo para tu usuario. No la subas a git.

| Herramienta | Qué devuelve |
|---|---|
| `list_coffees` | Cafés activos, con origen, proceso y cantidad de extracciones. |
| `get_brew_history` | Extracciones, de la más nueva a la más vieja. Filtro por café y fecha. Sin filtro, las cinco más nuevas. Máximo 30. |
| `get_recipe` | Receta guardada: dosis, salida, molienda y equipo. Sin tiempo ni evaluación. |

Las fotos no salen. Un esquema distinto de 1–20 se rechaza. `COFFEE_DIAL_BACKUP` sigue sirviendo para leer un archivo en las pruebas.

`npm test --prefix mcp` no usa datos reales.
