import { brewHistory, findRecipes, listCoffees, parseSyncDocument } from "../../mcp/src/backup.js";
import { commitRecipe } from "./recipe.js";
import { commitShot } from "./shot.js";

const readOnly = {
  readOnlyHint: true,
  destructiveHint: false,
  idempotentHint: true,
  openWorldHint: false,
};

const tools = [
  {
    name: "list_coffees",
    title: "Cafés",
    description:
      "Lista los cafés de la copia sincronizada de Coffee Dial. Devuelve nombre, tostador, origen, proceso y cuántas extracciones tiene cada uno. No incluye fotos ni el historial. La respuesta trae la revisión de esa copia.",
    inputSchema: {
      type: "object",
      properties: {
        includeArchived: {
          type: "boolean",
          description: "Incluir cafés archivados. Si no se indica, quedan afuera.",
        },
      },
    },
    annotations: readOnly,
  },
  {
    name: "get_brew_history",
    title: "Extracciones",
    description:
      "Devuelve extracciones de la copia sincronizada, de la más nueva a la más vieja. Se puede filtrar por café (nombre, tostador, origen, proceso o id) y por fecha. Cada una trae dosis, salida, relación, tiempo, molienda, puntaje, notas, etiquetas y perfil. Las horas están en UTC. Si el teléfono todavía no sincronizó, esa extracción no está.",
    inputSchema: {
      type: "object",
      properties: {
        coffee: { type: "string", description: "Café a buscar. Coincide con nombre, tostador, origen, proceso o id." },
        since: { type: "string", description: "Desde esta fecha, AAAA-MM-DD o ISO. Un día solo empieza a las 00:00 UTC." },
        until: { type: "string", description: "Hasta esta fecha, AAAA-MM-DD o ISO. Un día solo termina a las 23:59 UTC." },
        limit: { type: "integer", minimum: 1, maximum: 30, description: "Cuántas extracciones devolver. Entre 1 y 30. Si no se indica, 5." },
      },
    },
    annotations: readOnly,
  },
  {
    name: "get_recipe",
    title: "Receta",
    description:
      "Busca recetas guardadas en la copia sincronizada por nombre, café, tostador o id. Una receta es la configuración para preparar: no tiene el tiempo ni la evaluación de una extracción.",
    inputSchema: {
      type: "object",
      properties: {
        query: { type: "string", description: "Texto o id de la receta. Si se omite, devuelve hasta 30 recetas." },
      },
    },
    annotations: readOnly,
  },
];

const saveRecipeTool = {
  name: "save_recipe",
  title: "Guardar receta",
  description:
    "Guarda una receta en la copia sincronizada de esta cuenta. Una receta es la configuración para preparar: café, dosis, salida y molienda. No guarda el tiempo, la evaluación ni las etiquetas de una extracción, y no modifica cafés ni extracciones. Sin id crea una receta nueva. Con el id de una receta existente, la reemplaza. Si alguien cambió esa misma receta, no la pisa y devuelve las dos.",
  inputSchema: {
    type: "object",
    properties: {
      id: { type: "string", description: "Id de una receta existente. Si se omite, se crea una nueva." },
      name: { type: "string", description: "Nombre de la receta." },
      coffee: { type: "string", description: "Nombre del café. No hace falta que el café esté en el catálogo." },
      roaster: { type: "string", description: "Tostador. Puede ir vacío." },
      dose: { type: "number", description: "Dosis en gramos, entre 0,1 y 100." },
      output: { type: "number", description: "Salida en gramos, entre 0,1 y 1000." },
      grind: { type: "string", description: "Molienda, como la anota la persona." },
      temperature: { type: "number", description: "Temperatura opcional, entre 1 y 100." },
      milk: { type: "number", description: "Leche opcional, en mililitros, entre 1 y 999." },
      extraWater: { type: "number", description: "Agua extra opcional, en mililitros, entre 1 y 1000." },
      machine: { type: "string" },
      grinder: { type: "string" },
      cup: { type: "string" },
      style: { type: "string", description: "Estilo opcional, hasta 100 caracteres." },
      milkFoam: { type: "string", enum: ["NONE", "LOW", "MEDIUM", "HIGH"], description: "Espuma opcional." },
    },
    required: ["name", "coffee", "dose", "output", "grind"],
  },
  annotations: { readOnlyHint: false, destructiveHint: false, idempotentHint: false, openWorldHint: false },
};

const saveShotTool = {
  name: "save_shot",
  title: "Guardar extracción",
  description:
    "Guarda una extracción en la copia sincronizada de esta cuenta. El café tiene que existir: se busca por nombre exacto o por id, y el catálogo no se modifica. Tampoco se modifican recetas ni equipo. Sin id crea una extracción; hacen falta café, dosis, salida, tiempo y molienda. El puntaje, si no se indica, queda en 3. Con el id de una extracción existente, cambia solo los campos enviados y conserva el resto, incluidas las notas y las etiquetas. Si alguien cambió esa misma extracción, no la pisa y devuelve las dos.",
  inputSchema: {
    type: "object",
    properties: {
      id: { type: "string", description: "Id de una extracción existente. Si se omite, se crea una nueva." },
      coffee: { type: "string", description: "Nombre exacto o id de un café que ya está en el catálogo." },
      roaster: { type: "string", description: "Tostador, solo para distinguir dos cafés con el mismo nombre." },
      dose: { type: "number", description: "Dosis en gramos, entre 0,1 y 100." },
      output: { type: "number", description: "Salida en gramos, entre 0,1 y 1000." },
      seconds: { type: "number", description: "Tiempo total en segundos, entre 0,1 y 600." },
      grind: { type: "string", description: "Molienda, como la anota la persona." },
      rating: { type: "integer", minimum: 1, maximum: 5, description: "Puntaje de 1 a 5. En una extracción nueva, si se omite, queda en 3." },
      notes: { type: "string", description: "Notas. Si se omiten al editar, se conservan." },
      tags: { type: "array", items: { type: "string" }, description: "Hasta 12 etiquetas, de 40 caracteres. Si se omiten al editar, se conservan." },
      at: { type: "string", description: "Fecha ISO. En una extracción nueva, si se omite, es ahora. Al editar, si se omite, se conserva." },
      temperature: { type: "number", description: "Temperatura opcional, entre 1 y 100." },
      firstDrop: { type: "number", description: "Segundos hasta la primera gota. No puede superar el tiempo total." },
      milk: { type: "number", description: "Leche opcional, en mililitros, entre 1 y 999." },
      milkFoam: { type: "string", enum: ["NONE", "LOW", "MEDIUM", "HIGH"], description: "Espuma opcional." },
      extraWater: { type: "number", description: "Agua extra opcional, en mililitros, entre 1 y 1000." },
      style: { type: "string", description: "Estilo opcional, hasta 100 caracteres." },
      machine: { type: "string", description: "Máquina. Si el nombre coincide con una sola del catálogo, se vincula. No crea equipo." },
      grinder: { type: "string", description: "Molino. Si el nombre coincide con uno solo del catálogo, se vincula. No crea equipo." },
      cup: { type: "string", description: "Taza. Si el nombre coincide con una sola del catálogo, se vincula. No crea equipo." },
    },
  },
  annotations: { readOnlyHint: false, destructiveHint: false, idempotentHint: false, openWorldHint: false },
};

const readers = {
  list_coffees: listCoffees,
  get_brew_history: brewHistory,
  get_recipe: findRecipes,
};

const supportedProtocols = new Set(["2025-03-26", "2025-06-18"]);

export async function handleMcp(request, load, respond, options = {}) {
  if (request.method !== "POST") return respond.json({ error: "method_not_allowed" }, 405);
  let message;
  try {
    message = await readMessage(request);
  } catch (error) {
    const status = error.status || 400;
    return respond.json({ error: error.message || "invalid" }, status);
  }
  if (!message || typeof message !== "object" || Array.isArray(message)) {
    return respond.json({ error: "invalid" }, 400);
  }
  if (message.id == null) return respond.accepted();
  const outcome = await dispatch(message.method, message.params, load, options);
  return respond.json({ jsonrpc: "2.0", id: message.id, ...outcome });
}

async function dispatch(method, params, load, options) {
  if (method === "initialize") {
    const requested = params?.protocolVersion;
    return {
      result: {
        protocolVersion: supportedProtocols.has(requested) ? requested : "2025-06-18",
        capabilities: { tools: { listChanged: false } },
        serverInfo: { name: "coffee-dial", version: "0.1.0" },
      },
    };
  }
  if (method === "ping") return { result: {} };
  if (method === "tools/list") return { result: { tools: listedTools(options) } };
  if (method !== "tools/call") {
    return { error: { code: -32601, message: "method_not_found" } };
  }
  const name = params?.name;
  if (name === "save_recipe") return saveRecipe(load, options, params?.arguments);
  if (name === "save_shot") return saveShot(load, options, params?.arguments);
  const read = readers[name];
  if (!read) return { result: { content: [{ type: "text", text: "Herramienta desconocida." }], isError: true } };
  const args = params?.arguments && typeof params.arguments === "object" && !Array.isArray(params.arguments)
    ? params.arguments
    : {};
  try {
    const diary = parseSyncDocument(JSON.stringify(await load()));
    return { result: { content: [{ type: "text", text: JSON.stringify(read(diary, args)) }] } };
  } catch (error) {
    const message = error instanceof Error ? error.message : "No pude leer el diario.";
    return { result: { content: [{ type: "text", text: message }], isError: true } };
  }
}

function listedTools(options) {
  const extra = [];
  if (options.canSave) extra.push(saveRecipeTool);
  if (options.canSaveShots) extra.push(saveShotTool);
  return [...tools, ...extra];
}

async function saveShot(load, options, rawArgs) {
  if (!options.canSaveShots || typeof options.write !== "function") {
    return { result: { content: [{ type: "text", text: "Esta sesión no puede guardar extracciones. Volvé a entrar para hacerlo." }], isError: true } };
  }
  const args = rawArgs && typeof rawArgs === "object" && !Array.isArray(rawArgs) ? rawArgs : {};
  try {
    const outcome = await commitShot(load, options.write, args);
    if (outcome.conflict) {
      return { result: { isError: true, content: [{ type: "text", text: JSON.stringify({ saved: false, conflict: true, current: outcome.current, attempted: outcome.attempted }) }] } };
    }
    return { result: { content: [{ type: "text", text: JSON.stringify({ saved: true, revision: outcome.revision, shot: outcome.shot }) }] } };
  } catch (error) {
    return { result: { content: [{ type: "text", text: failureText(error) }], isError: true } };
  }
}

async function saveRecipe(load, options, rawArgs) {
  if (!options.canSave || typeof options.write !== "function") {
    return { result: { content: [{ type: "text", text: "Esta sesión solo puede leer. Volvé a entrar para guardar recetas." }], isError: true } };
  }
  const args = rawArgs && typeof rawArgs === "object" && !Array.isArray(rawArgs) ? rawArgs : {};
  try {
    const outcome = await commitRecipe(load, options.write, args);
    if (outcome.conflict) {
      return { result: { isError: true, content: [{ type: "text", text: JSON.stringify({ saved: false, conflict: true, current: outcome.current, attempted: outcome.attempted }) }] } };
    }
    return { result: { content: [{ type: "text", text: JSON.stringify({ saved: true, revision: outcome.revision, recipe: outcome.recipe }) }] } };
  } catch (error) {
    return { result: { content: [{ type: "text", text: failureText(error) }], isError: true } };
  }
}

function failureText(error) {
  const message = error instanceof Error ? error.message : "No pude guardar la receta.";
  return {
    invalid_recipe: "La receta no entra en el diario.",
    invalid_shot: "La extracción no entra en el diario.",
    invalid_shot_tags: "Las etiquetas no entran en el diario.",
    invalid_milk_foam: "La espuma tiene que ser NONE, LOW, MEDIUM o HIGH.",
    backup_upgrade_required: "La copia en la nube es más nueva.",
    sync_capacity: "El diario no tiene lugar para este cambio.",
  }[message] || message;
}

async function readMessage(request) {
  const declared = Number.parseInt(request.headers.get("Content-Length") || "0", 10);
  if (Number.isFinite(declared) && declared > 100_000) {
    throw Object.assign(new Error("payload_too_large"), { status: 400 });
  }
  const text = await request.text();
  if (new TextEncoder().encode(text).byteLength > 100_000) {
    throw Object.assign(new Error("payload_too_large"), { status: 400 });
  }
  try {
    return JSON.parse(text);
  } catch {
    throw Object.assign(new Error("invalid"), { status: 400 });
  }
}
