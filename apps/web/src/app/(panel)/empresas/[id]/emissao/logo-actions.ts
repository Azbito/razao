"use server";

import { refresh } from "next/cache";
import { act, type ActionState } from "@/lib/action";
import { ensureOk, multipart, unwrap } from "@/lib/api/client";
import { formReader } from "@/lib/form-data";

export async function uploadLogo(companyId: string, _: ActionState, form: FormData): Promise<ActionState> {
  const file = formReader(form).file("file");
  if (!file) return { ok: false, message: "Escolha a imagem do logo.", fields: { file: "Escolha um arquivo PNG, JPEG ou WebP." } };
  const result = await act(null, async (client) =>
    unwrap(await client.PUT("/api/companies/{companyId}/logo", { params: { path: { companyId } }, ...multipart({ file }) })),
  );
  if (!result.ok) return result;
  refresh();
  return { ok: true, message: "Logo guardado. Ele sai no DANFE das próximas impressões." };
}

export async function removeLogo(companyId: string): Promise<ActionState> {
  const result = await act(null, async (client) => ensureOk(await client.DELETE("/api/companies/{companyId}/logo", { params: { path: { companyId } } })));
  if (!result.ok) return result;
  refresh();
  return { ok: true, message: "Logo removido." };
}
