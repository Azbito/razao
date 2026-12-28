"use server";

import { act, type ActionState } from "@/lib/action";
import { multipart, unwrap, type Schemas } from "@/lib/api/client";

export type ImportReport = Schemas["DocumentImportReport"];

export async function importDocuments(companyId: string, _: ActionState<ImportReport>, form: FormData): Promise<ActionState<ImportReport>> {
  const files = form.getAll("files").filter((file) => file instanceof File && file.size > 0).filter((file) => typeof file !== "string");
  if (files.length === 0) return { ok: false, message: "Escolha os arquivos XML ou um ZIP com eles." };
  const result = await act(null, async (client) =>
    unwrap(await client.POST("/api/companies/{companyId}/documents/import", { params: { path: { companyId } }, ...multipart({ files }) })),
  );
  return result.ok ? { ok: true, data: result.value } : result;
}
