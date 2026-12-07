### 🛠️ Novidades da Versão v0.60.123

- **Correção ao Ocultar Barra de Status:** Corrigido bug em que a barra de status reaparecia ao voltar para a tela inicial devido à leitura assíncrona inicial no `HomeRoute`, reaplicação em `onResume`/`onWindowFocusChanged` e fallback no cancelamento da animação do `StatusBarFader`.
