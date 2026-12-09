# Coffee Dial MCP

Servidor local de solo lectura. Lee una exportación `coffee-dial-backup` y responde tres consultas. No abre la base del teléfono, no entra a la cuenta y no escribe.

La exportación se hace en la app, en Cuenta → Backup → Exportar backup. Guardá el JSON fuera de este repositorio: puede tener notas. Cada respuesta incluye `exportedAt`. Si el archivo es viejo, el historial también lo es.

## Herramientas

| Herramienta | Qué devuelve |
|---|---|
| `list_coffees` | Cafés activos, con origen, proceso y cantidad de extracciones. |
| `get_brew_history` | Extracciones, de la más nueva a la más vieja. Filtro por café y fecha. Sin filtro, las cinco más nuevas. Máximo 30. |
| `get_recipe` | Receta guardada: dosis, salida, molienda y equipo. Sin tiempo ni evaluación. |

Las fotos no salen del proceso. Un esquema distinto de 1–20 se rechaza.

## Uso

```sh
npm install --prefix mcp
COFFEE_DIAL_BACKUP=/ruta/coffee-dial-backup.json npm start --prefix mcp
```

En el cliente MCP, el proceso es `node` con el argumento `mcp/src/index.js` y la variable `COFFEE_DIAL_BACKUP`. Reemplazar el archivo y volver a preguntar alcanza: cada consulta lo lee de nuevo.

```json
{
  "mcpServers": {
    "coffee-dial": {
      "command": "node",
      "args": ["/ruta/absoluta/coffee-dial/mcp/src/index.js"],
      "env": {
        "COFFEE_DIAL_BACKUP": "/ruta/absoluta/coffee-dial-backup.json"
      }
    }
  }
}
```

`npm test --prefix mcp` cubre el lector. No usa datos reales.
