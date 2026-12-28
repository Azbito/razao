import "server-only";
import { cache } from "react";
import { auth } from "@/auth";
import { api, load } from "@/lib/api/client";
import { reads, writes, type Area, type Permissions } from "@/lib/permissions";

export type User = {
  name: string;
  role: string;
  administrator: boolean;
  allCompanies: boolean;
  /** Entrou, mas o administrador ainda não liberou nada. */
  pending: boolean;
  permissions: Permissions;
  reads: (area: Area) => boolean;
  writes: (area: Area) => boolean;
};

/** Só o que a interface precisa, sem tokens. Quem decide o que pode é a API; aqui é para não oferecer o que ela recusa. */
export const currentUser = cache(async (): Promise<User | null> => {
  const session = await auth();
  if (!session?.user) return null;
  const me = load(await (await api()).GET("/api/me"));
  const access = { administrator: me.administrator, permissions: me.permissions };
  return {
    name: me.name,
    role: me.role ?? (me.administrator ? "Administrador" : "Aguardando liberação"),
    allCompanies: me.allCompanies,
    pending: me.pending,
    ...access,
    reads: (area) => reads(access, area),
    writes: (area) => writes(access, area),
  };
});
