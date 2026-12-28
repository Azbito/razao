"use server";

import { refresh } from "next/cache";
import { act, type ActionState } from "@/lib/action";
import { ensureOk, multipart, unwrap } from "@/lib/api/client";
import { formatDate } from "@/lib/format";
import { formReader } from "@/lib/form-data";

export async function uploadCertificate(companyId: string, _: ActionState, form: FormData): Promise<ActionState> {
  const file = formReader(form).file("file");
  const password = form.get("password");
  if (!file) return { ok: false, message: "Escolha o arquivo do certificado.", fields: { file: "Escolha o arquivo .pfx ou .p12." } };
  const result = await act(null, async (client) =>
    unwrap(
      await client.PUT("/api/companies/{companyId}/certificate", {
        params: { path: { companyId } },
        // A senha vai como foi digitada: espaço no começo ou no fim faz parte dela.
        ...multipart({ file, password: typeof password === "string" ? password : "" }),
      }),
    ),
  );
  if (!result.ok) return result;
  refresh();
  return { ok: true, message: `Certificado guardado. Vale até ${formatDate(result.value.validTo)}.` };
}

export async function removeCertificate(companyId: string): Promise<ActionState> {
  const result = await act(null, async (client) => ensureOk(await client.DELETE("/api/companies/{companyId}/certificate", { params: { path: { companyId } } })));
  if (!result.ok) return result;
  refresh();
  return { ok: true, message: "Certificado removido." };
}
