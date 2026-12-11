# LUMIN Launcher 6.0 — v5.8 + LUMIN Estúdio (assets/estudio)

Requisitos: JDK 17, Android SDK 35, Gradle 8.9, Android Studio. O ZIP original não tem wrapper Gradle. Na raiz, executar `gradle wrapper --gradle-version 8.9`, depois `gradlew.bat testReleaseUnitTest assembleRelease` (Windows) ou `./gradlew testReleaseUnitTest assembleRelease` (Linux). Sem variáveis de assinatura, a release fica unsigned. Para atualizar uma instalação existente é necessário o mesmo keystore original. Configurar localmente LUMIN_KEYSTORE (caminho absoluto), LUMIN_STORE_PASSWORD, LUMIN_KEY_ALIAS, LUMIN_KEY_PASSWORD sem os colocar no repositório. Não partilhar estes valores.

## Estado
- Preserva UI e serviços originais. Protocolo textual de ferramentas existente ampliado; não é function calling JSON nativo. Chamadas abrem marcador, SMS abre compositor. Resposta automática por notificações foi desativada no caminho de chat até existir confirmação explícita.
- Motor de difusão suspenso no chat por conflito ABI; arte procedural continua. Timeout de 50 segundos solicitado por coroutine, mas I/O bloqueante e inferência nativa podem exceder esse prazo. Não é uma garantia de watchdog.
- Validação ZIP normal e com prefixo de quatro zeros; não prova compatibilidade do modelo. Outros modelos preservados; ficheiros inválidos existentes podem exigir reinstalação manual.
- Chave fora do código, backup Android desativado; armazenamento original em preferências ainda não cifrado. Endpoints/modelos cloud herdados não validados ao vivo.
- Sem implementação nova de acesso ao ecrã, calendário geral, WhatsApp com confirmação própria, migração LiteRT-LM ou HeartMuLa. Revisão Google Play pendente.
- Gradle/SDK ausentes no ambiente de execução, sem APK e sem execução da suite Android. Teste JVM isolado TaskArchive: 4/4. Testar no S26: home, microfone, chamada, confirmação, SMS, 402, modo avião, modelo truncado e geração de imagens.
