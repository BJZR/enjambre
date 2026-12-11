#!/usr/bin/env node
/*
 * Genera app/src/main/assets/catalog.json a partir de https://models.dev/api.json
 * Uso: node tools/gen_catalog.js ruta/models.json
 *
 * Mantiene el catálogo pequeño: OpenCode completo (incluye modelos gratis),
 * OpenRouter gratis + top, y los proveedores principales con sus modelos
 * compatibles con tool calling.
 */
const fs = require("fs");
const path = require("path");

const src = process.argv[2] || "/tmp/models.json";
const out = process.argv[3] || path.join(__dirname, "..", "app", "src", "main", "assets", "catalog.json");
const raw = JSON.parse(fs.readFileSync(src, "utf8"));

const API_FALLBACK = {
  google: "https://generativelanguage.googleapis.com/v1beta/openai",
  groq: "https://api.groq.com/openai/v1",
  openai: "https://api.openai.com/v1",
  anthropic: "https://api.anthropic.com/v1",
  xai: "https://api.x.ai/v1",
  mistral: "https://api.mistral.ai/v1",
  cerebras: "https://api.cerebras.ai/v1",
  opencode: "https://opencode.ai/inference/openai/v1",
  openrouter: "https://openrouter.ai/api/v1",
  deepseek: "https://api.deepseek.com",
  moonshotai: "https://api.moonshot.ai/v1",
  alibaba: "https://dashscope-intl.aliyuncs.com/compatible-mode/v1",
  zhipuai: "https://open.bigmodel.cn/api/paas/v4",
  "fireworks-ai": "https://api.fireworks.ai/inference/v1",
};

// Orden de aparición en la app.
const ORDER = [
  "opencode", "openrouter", "google", "groq", "cerebras", "deepseek",
  "openai", "anthropic", "xai", "mistral", "moonshotai", "alibaba",
  "zhipuai", "fireworks-ai",
];

const LIMITS = { opencode: 200, openrouter: 120, google: 35, groq: 20, cerebras: 20, deepseek: 15, openai: 30, anthropic: 20, xai: 20, mistral: 25, moonshotai: 15, alibaba: 25, zhipuai: 20, "fireworks-ai": 30 };

function cost(m) {
  const c = m.cost || {};
  return [Number(c.input || 0), Number(c.output || 0)];
}

function model(m) {
  const mods = (m.modalities && m.modalities.input) || ["text"];
  return {
    id: m.id,
    name: m.name || m.id,
    tool: m.tool_call !== false,
    reasoning: !!m.reasoning,
    vision: mods.includes("image"),
    ctx: (m.limit && m.limit.context) || 0,
    maxOut: (m.limit && m.limit.output) || 0,
    costIn: cost(m)[0],
    costOut: cost(m)[1],
    date: m.release_date || m.last_updated || "",
  };
}

const providers = [];
for (const pid of ORDER) {
  const p = raw[pid];
  if (!p) continue;
  let ms = Object.values(p.models || {}).map(model);
  // Preferir modelos que soportan tools y recientes.
  const free = ms.filter((m) => m.costIn === 0 && m.costOut === 0);
  const paid = ms.filter((m) => !(m.costIn === 0 && m.costOut === 0));
  paid.sort((a, b) => {
    if (a.tool !== b.tool) return a.tool ? -1 : 1;
    if (a.date !== b.date) return a.date < b.date ? 1 : -1;
    return a.name.localeCompare(b.name);
  });
  free.sort((a, b) => (a.tool !== b.tool ? (a.tool ? -1 : 1) : a.name.localeCompare(b.name)));
  const limit = LIMITS[pid] || 25;
  ms = pid === "opencode" ? free.concat(paid.slice(0, Math.max(0, limit - free.length))) : free.concat(paid.slice(0, limit));
  // OpenRouter: solo gratis + top con tools.
  providers.push({
    id: pid,
    name: DISPLAY_NAMES[pid] || p.name || pid,
    api: p.api || API_FALLBACK[pid] || "",
    env: (p.env || []).slice(0, 3),
    doc: p.doc || "",
    models: ms.slice(0, limit),
  });
}

// Nombres visibles (models.dev usa algunos nombres internos poco claros).
const DISPLAY_NAMES = {
  xai: "xAI",
  moonshotai: "Moonshot AI",
  zhipuai: "Zhipu AI",
};

const catalog = {
  updated: new Date().toISOString().slice(0, 10),
  providers,
};

fs.writeFileSync(out, JSON.stringify(catalog));
const size = fs.statSync(out).size;
const total = providers.reduce((a, p) => a + p.models.length, 0);
console.log(`catalog.json: ${(size / 1024).toFixed(1)} KiB, ${providers.length} proveedores, ${total} modelos`);
for (const p of providers) {
  const f = p.models.filter((m) => m.costIn === 0 && m.costOut === 0).length;
  console.log(` - ${p.id}: ${p.models.length} (${f} gratis) ${p.api || "SIN API"}`);
}
