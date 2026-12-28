`multiple-items-response.json` é uma saída real da Calculadora de Tributos, copiada de
[ReceitaFederal/calculadora-rtc-regime-regular](https://github.com/ReceitaFederal/calculadora-rtc-regime-regular)
(`src/test/resources/saidas/Teste_Varios_Itens.json`), licença MIT, Secretaria Especial da Receita Federal do Brasil.

O exemplo da Receita ainda traz a memória de cálculo dentro de cada tributo. O serviço na versão 1.7.3 devolve CBS e IBS
num objeto `memoriaCalculo` do grupo `IBSCBS`; esse formato está coberto em `CalculationMapperTest`.
