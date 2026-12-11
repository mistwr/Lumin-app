# LUMIN Launcher

Launcher Android do ecossistema LUMIN AI (Kotlin + Jetpack Compose) com o **LUMIN Estúdio** integrado
(Webcraft ao vivo, Filmes, Emergência, Money, Ementas, Music, PDFs, Histórias e Fábrica de APKs).

- Código nativo: `app/src/main/java/pt/lumin/launcher/`
- Estúdio (web dentro da app): `app/src/main/assets/estudio/index.html`
- Guia de compilação: [GUIA-BUILD.md](GUIA-BUILD.md)

## APK automático
Cada alteração no `main` compila no GitHub Actions. Com a chave configurada, o APK assinado aparece em **Releases**.

Secrets do repositório (Settings → Secrets and variables → Actions):
- `LUMIN_KEYSTORE_B64` — o ficheiro `LUMIN-chave-assinatura.jks` em base64
- `LUMIN_KEYSTORE_PASSWORD` — a password da chave

⚠️ Nunca ponhas o `.jks` nem a password dentro do repositório: ele é público.
