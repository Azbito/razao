import { Botao, Entrada } from "./ui";

/** Formulário GET: muda o ?period= da URL sem JavaScript. */
export function SeletorCompetencia({ valor, nome = "period" }: { valor: string; nome?: string }) {
  return (
    <form className="flex items-end gap-2">
      <label className="flex flex-col gap-1 text-sm">
        <span className="font-medium text-stone-700">Competência</span>
        <Entrada type="month" name={nome} defaultValue={valor} required />
      </label>
      <Botao type="submit" variante="secundario">
        Ver
      </Botao>
    </form>
  );
}
