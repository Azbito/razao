export const ListView = {
  TABLE: "table",
  CARDS: "cards",
} as const;
export type ListView = (typeof ListView)[keyof typeof ListView];

export const LIST_VIEW_COOKIE = "razao-list-view";

/** Sem escolha, ou com um valor que não existe mais, vale a grade. */
export const parseListView = (value: unknown): ListView => (value === ListView.CARDS ? ListView.CARDS : ListView.TABLE);
