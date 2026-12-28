import "server-only";

/** O navegador não fala com a API: os downloads passam por aqui, com o token do usuário. */
export function download({ data, response }: { data?: BodyInit; response: Response }, contentType: string, filename: string) {
  if (!response.ok || data === undefined) {
    return new Response("Arquivo não encontrado.", { status: response.status === 401 ? 401 : 404, headers: { "Content-Type": "text/plain; charset=utf-8" } });
  }
  return new Response(data, {
    headers: {
      "Content-Type": contentType,
      "Content-Disposition": response.headers.get("Content-Disposition") ?? `attachment; filename="${filename}"`,
      "Cache-Control": "private, no-store",
    },
  });
}

export const XML = "application/xml; charset=utf-8";
export const PDF = "application/pdf";
