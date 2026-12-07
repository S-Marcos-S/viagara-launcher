### 🔒 Novidades da Versão v0.60.121

- **Telemetria Open-Source Opt-In:** Implementação de monitoramento opcional via **Aptabase** (usuários ativos anônimos) e **GlitchTip / Sentry SDK** (logs de erros e falhas), desativado por padrão até confirmação explícita do usuário.
- **Segurança Privilegiada (Root / Visualizer):** Verificação de assinatura e versão do APK antes de instalação via root, validação rigorosa de nomes de pacote antes de comandos `su`, validação de UID no socket do visualizador de áudio e remoção de caminhos inseguros em `/data/local/tmp`.
- **Proteção de Rede, Backup e Receivers:** Bloqueio de tráfego HTTP cleartext, validação HTTPS em redirecionamentos, limites de descompressão ZIP em backups, desativação de `allowBackup`, correção de `goAsync()` e isolamento de receivers internos.
