import { beforeEach, expect, it, vi } from "vitest";

const session = vi.hoisted(() => ({ current: null as { accessToken?: string; error?: string } | null }));
vi.mock("@/auth", () => ({ auth: async () => session.current }));

const { act } = await import("./action");
const { unwrap } = await import("./api/client");

const answer = vi.fn<(request: Request) => Promise<Response>>();
vi.stubGlobal("fetch", answer);

const problem = (status: number, body: object) =>
  new Response(JSON.stringify({ title: "Erro", status, ...body }), { status, headers: { "Content-Type": "application/problem+json" } });
const submit = (form = new FormData()) => act(form, async (client) => unwrap(await client.GET("/api/companies")));

beforeEach(() => {
  session.current = { accessToken: "token" };
  answer.mockReset();
});

it("manda o token e a chave que impede o envio repetido", async () => {
  answer.mockResolvedValue(Response.json([]));
  const form = new FormData();
  form.set("idempotencyKey", "chave-1");
  expect(await submit(form)).toEqual({ ok: true, value: [] });
  const { headers } = answer.mock.calls[0][0];
  expect(headers.get("Authorization")).toBe("Bearer token");
  expect(headers.get("Idempotency-Key")).toBe("chave-1");
});

it("erro da API vira mensagem, código e erro por campo", async () => {
  answer.mockResolvedValue(
    problem(400, { code: "GER-001", detail: "Campos inválidos", errors: [{ field: "items[0].amount", message: "deve ser maior que 0" }], details: [{ item: 1, reason: "NCM" }] }),
  );
  expect(await submit()).toEqual({
    ok: false,
    code: "GER-001",
    message: "Campos inválidos",
    fields: { "items[0].amount": "deve ser maior que 0" },
    details: ["1 · NCM"],
  });
});

it("erro sem corpo da API ainda diz algo", async () => {
  answer.mockResolvedValue(new Response("<html>bad gateway</html>", { status: 502 }));
  expect(await submit()).toMatchObject({ ok: false, code: "GER-999" });
});

it("sessão vencida não chama a API e avisa sem trocar de página", async () => {
  session.current = { accessToken: "token", error: "RefreshFailed" };
  expect(await submit()).toMatchObject({ ok: false, sessionExpired: true });
  expect(answer).not.toHaveBeenCalled();
});

it("API fora do ar vira aviso; defeito nosso continua sendo erro", async () => {
  answer.mockRejectedValueOnce(new TypeError("fetch failed"));
  expect(await submit()).toMatchObject({ ok: false });
  await expect(act(null, async () => Promise.reject(new Error("defeito")))).rejects.toThrow("defeito");
});
