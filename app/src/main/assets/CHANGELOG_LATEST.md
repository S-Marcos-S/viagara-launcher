### 🚀 Novidades da Versão v0.63.1 (Beta)

- **Gaveta de Apps — Fling Sem Engasgos & Fechamento em 1 Puxada:** Corrigida a recriação de nós `pointerInput` por linha reciclada durante o fling, migrado `onPlaced` para 1× por linha (5× menos callbacks/frame), trocado rótulo para `BasicText` pré-mesclado, adicionado fast-path sem alocações no `IconCache` e reduzido o custo de blur do Liquid Glass (25%).
- **Fechamento Instantâneo no Topo:** A puxada para baixo no início da lista agora é interceptada antes do overscroll elástico do Android 12+, fechando a gaveta na primeira puxada.
