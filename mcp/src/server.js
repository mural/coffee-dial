import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { z } from "zod";
import { brewHistory, findRecipes, listCoffees } from "./backup.js";
import { loadDiary } from "./diary.js";

const readOnly = {
  readOnlyHint: true,
  destructiveHint: false,
  idempotentHint: true,
  openWorldHint: false,
};

function answer(read) {
  return async (args) => {
    try {
      const diary = await loadDiary();
      return { content: [{ type: "text", text: JSON.stringify(read(diary, args)) }] };
    } catch (error) {
      const message = error instanceof Error ? error.message : "No pude leer el diario.";
      return { isError: true, content: [{ type: "text", text: message }] };
    }
  };
}

export function createServer() {
  const server = new McpServer({ name: "coffee-dial", version: "0.1.0" });

  server.registerTool(
    "list_coffees",
    {
      title: "Cafés",
      description:
        "Lista los cafés de la copia sincronizada de Coffee Dial. Devuelve nombre, tostador, origen, proceso y cuántas extracciones tiene cada uno. No incluye fotos ni el historial. La respuesta trae la revisión de esa copia.",
      inputSchema: {
        includeArchived: z
          .boolean()
          .optional()
          .describe("Incluir cafés archivados. Si no se indica, quedan afuera."),
      },
      annotations: readOnly,
    },
    answer(listCoffees),
  );

  server.registerTool(
    "get_brew_history",
    {
      title: "Extracciones",
      description:
        "Devuelve extracciones de la copia sincronizada, de la más nueva a la más vieja. Se puede filtrar por café (nombre, tostador, origen, proceso o id) y por fecha. Cada una trae dosis, salida, relación, tiempo, molienda, puntaje, notas, etiquetas y perfil. Las horas están en UTC. Si el teléfono todavía no sincronizó, esa extracción no está.",
      inputSchema: {
        coffee: z
          .string()
          .optional()
          .describe(
            "Café a buscar. Coincide con nombre, tostador, origen, proceso o id, sin distinguir mayúsculas ni acentos.",
          ),
        since: z
          .string()
          .optional()
          .describe("Desde esta fecha, AAAA-MM-DD o ISO. Un día solo empieza a las 00:00 UTC."),
        until: z
          .string()
          .optional()
          .describe("Hasta esta fecha, AAAA-MM-DD o ISO. Un día solo termina a las 23:59 UTC."),
        limit: z
          .number()
          .int()
          .min(1)
          .max(30)
          .optional()
          .describe("Cuántas extracciones devolver. Entre 1 y 30. Si no se indica, 5."),
      },
      annotations: readOnly,
    },
    answer(brewHistory),
  );

  server.registerTool(
    "get_recipe",
    {
      title: "Receta",
      description:
        "Busca recetas guardadas en la copia sincronizada por nombre, café, tostador o id. Una receta es la configuración para preparar: no tiene el tiempo ni la evaluación de una extracción.",
      inputSchema: {
        query: z
          .string()
          .optional()
          .describe("Texto o id de la receta. Si se omite, devuelve hasta 30 recetas."),
      },
      annotations: readOnly,
    },
    answer(findRecipes),
  );

  return server;
}
