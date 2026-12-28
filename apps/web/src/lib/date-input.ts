/**
 * Datas digitadas em pt-BR. O formulário continua enviando o mesmo texto que os campos nativos enviavam:
 * AAAA-MM-DD, AAAA-MM ou AAAA-MM-DDTHH:mm.
 */
export type DateKind = "date" | "month" | "datetime";

const SHAPES = {
  date: { sizes: [2, 2, 4], separators: ["/", "/"], example: "dd/mm/aaaa" },
  month: { sizes: [2, 4], separators: ["/"], example: "mm/aaaa" },
  datetime: { sizes: [2, 2, 4, 2, 2], separators: ["/", "/", " ", ":"], example: "dd/mm/aaaa hh:mm" },
} as const;

export const placeholderFor = (kind: DateKind) => SHAPES[kind].example;

const ISO = {
  date: /^(\d{4})-(\d{2})-(\d{2})$/,
  month: /^(\d{4})-(\d{2})$/,
  datetime: /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/,
};

/** AAAA-MM-DD → dd/mm/aaaa. Texto que não é ISO volta vazio. */
export function toDisplay(kind: DateKind, iso: string) {
  const [, year, month, day, hour, minute] = ISO[kind].exec(iso) ?? [];
  if (!year) return "";
  if (kind === "month") return `${month}/${year}`;
  return kind === "date" ? `${day}/${month}/${year}` : `${day}/${month}/${year} ${hour}:${minute}`;
}

/** Põe as barras enquanto se digita: "01032027" → "01/03/2027", "1/3/" → "01/03/". Um ISO colado é convertido. */
export function mask(kind: DateKind, text: string) {
  const pasted = toDisplay(kind, text.trim());
  if (pasted) return pasted;
  const { sizes, separators } = SHAPES[kind];
  const parts = [""];
  for (const char of text) {
    const index = parts.length - 1;
    const last = index === sizes.length - 1;
    if (/\d/.test(char)) {
      if (parts[index].length < sizes[index]) parts[index] += char;
      else if (!last) parts.push(char);
    } else if (parts[index] !== "" && !last) {
      parts[index] = parts[index].padStart(sizes[index], "0");
      parts.push("");
    }
  }
  return parts.map((part, index) => (index === 0 ? part : separators[index - 1] + part)).join("");
}

const pad = (value: number, size = 2) => String(value).padStart(size, "0");

/** Recusa datas que não existem, como 31/02. */
function exists(iso: string) {
  const date = new Date(`${iso}T00:00:00Z`);
  return !Number.isNaN(date.getTime()) && date.toISOString().startsWith(iso);
}

/** Texto digitado → ISO, ou null se estiver incompleto ou não existir. */
export function toIso(kind: DateKind, text: string) {
  const masked = mask(kind, text);
  if (kind === "month") {
    const [, month, year] = /^(\d{2})\/(\d{4})$/.exec(masked) ?? [];
    return year && exists(`${year}-${month}-01`) ? `${year}-${month}` : null;
  }
  const [, day, month, year, time] = /^(\d{2})\/(\d{2})\/(\d{4})(?: (\d{2}:\d{2}))?$/.exec(masked) ?? [];
  const date = `${year}-${month}-${day}`;
  if (!year || !exists(date)) return null;
  if (kind === "date") return time ? null : date;
  return time && /^([01]\d|2[0-3]):[0-5]\d$/.test(time) ? `${date}T${time}` : null;
}

/** O que dizer no balão do navegador. Vazio: o valor serve (ou o campo está em branco). */
export function problem(kind: DateKind, text: string, min?: string, max?: string) {
  if (text === "") return "";
  const iso = toIso(kind, text);
  if (kind === "datetime" && !text.trim().includes(" ") && toIso("date", text.trim())) return "Falta a hora, como 14:30.";
  if (!iso) return `Digite uma data que existe, como ${SHAPES[kind].example}.`;
  if (min && iso < min) return `Escolha a partir de ${toDisplay(kind, min)}.`;
  if (max && iso > max) return `Escolha até ${toDisplay(kind, max)}.`;
  return "";
}

export function addDays(date: string, days: number) {
  const next = new Date(`${date}T00:00:00Z`);
  next.setUTCDate(next.getUTCDate() + days);
  return next.toISOString().slice(0, 10);
}

/** Mês a `offset` meses. Aceita AAAA-MM ou AAAA-MM-DD e devolve no mesmo formato, sem passar do fim do mês. */
export function addMonths(value: string, offset: number) {
  const [year, month, day] = value.split("-").map(Number);
  const first = new Date(Date.UTC(year, month - 1 + offset, 1));
  const prefix = `${pad(first.getUTCFullYear(), 4)}-${pad(first.getUTCMonth() + 1)}`;
  if (!day) return prefix;
  const lastDay = new Date(Date.UTC(first.getUTCFullYear(), first.getUTCMonth() + 1, 0)).getUTCDate();
  return `${prefix}-${pad(Math.min(day, lastDay))}`;
}

/** As seis semanas do calendário, de domingo a sábado. */
export function monthGrid(month: string) {
  const first = `${month}-01`;
  const start = addDays(first, -new Date(`${first}T00:00:00Z`).getUTCDay());
  return Array.from({ length: 6 }, (_, week) => Array.from({ length: 7 }, (_, day) => addDays(start, week * 7 + day)));
}

export const clamp = (value: string, min?: string, max?: string) => (min && value < min ? min : max && value > max ? max : value);
