"use server";

import { refresh } from "next/cache";
import { act, type ActionState } from "@/lib/action";
import { ensureOk, unwrap, type Schemas } from "@/lib/api/client";
import { formReader, oneOf } from "@/lib/form-data";
import { AREAS } from "@/lib/permissions";

export async function saveMember(id: string, _: ActionState, form: FormData): Promise<ActionState> {
  const { text, checked } = formReader(form);
  const body: Schemas["TeamMemberRequest"] = {
    roleId: text("roleId"),
    allCompanies: checked("allCompanies"),
    taxIdRoots: form.getAll("taxIdRoots").filter((root) => typeof root === "string"),
  };
  const result = await act(form, async (client) => ensureOk(await client.PUT("/api/team/members/{id}", { params: { path: { id } }, body })));
  if (!result.ok) return result;
  refresh();
  return { ok: true, message: "Acesso salvo." };
}

function roleData(form: FormData): Schemas["TeamRoleRequest"] {
  const { text, checked } = formReader(form);
  const permissions: Schemas["TeamRoleRequest"]["permissions"] = {};
  for (const { area } of AREAS) {
    const level = oneOf(["NONE", "READ", "WRITE"], text(area), "NONE");
    if (level !== "NONE") permissions[area] = level;
  }
  return { name: text("name") ?? "", administrator: checked("administrator"), permissions };
}

export async function saveRole(id: string | null, _: ActionState, form: FormData): Promise<ActionState> {
  const body = roleData(form);
  const result = await act(form, async (client) => {
    if (id) ensureOk(await client.PUT("/api/team/roles/{id}", { params: { path: { id } }, body }));
    else unwrap(await client.POST("/api/team/roles", { body }));
  });
  if (!result.ok) return result;
  refresh();
  return { ok: true, message: id ? "Função salva." : "Função criada." };
}

export async function removeRole(id: string): Promise<ActionState> {
  const result = await act(null, async (client) => ensureOk(await client.DELETE("/api/team/roles/{id}", { params: { path: { id } } })));
  if (!result.ok) return result;
  refresh();
  return { ok: true };
}
