/** O que dá para saber de uma nota só pela chave de acesso, sem ter o documento. */
export type AccessKeyParts = { number: string; issuer: string };

/**
 * NF-e e NFC-e: 44 posições. NFS-e nacional: 50. Emitente pessoa física vem com zeros à esquerda, e a
 * chave não diz que é CPF: nesse caso mostramos os 11 dígitos.
 */
export function readAccessKey(key: string): AccessKeyParts | null {
  const [issuer, number] = key.length === 44 ? [key.slice(6, 20), key.slice(25, 34)] : key.length === 50 ? [key.slice(9, 23), key.slice(23, 36)] : [];
  if (!issuer || !number || !/^\d+$/.test(number)) return null;
  return { number: String(Number(number)), issuer: issuer.startsWith("000") ? issuer.slice(3) : issuer };
}
