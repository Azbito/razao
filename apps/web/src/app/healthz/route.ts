/** Para o Docker e o Kubernetes: diz só que este servidor responde, não que a API responde. */
export function GET() {
  return new Response("ok", { headers: { "Cache-Control": "no-store" } });
}
