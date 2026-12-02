# Alterações relativamente à Fossify Phone

Base: Fossify Phone **1.11.1**, commit `4044183603b41d928ccd9391fbcf6a52e68a8eb6` (16-11-2026).

Este ficheiro lista **todas** as alterações a ficheiros que vieram do upstream. Os módulos
`connect-*`, `docs/`, `scripts/`, `FORK.md`, `FORK-CHANGES.md`, `NOTICE` e
`.github/workflows/connect-build.yml` são novos, e o upstream nunca lhes toca.

Regra: cada alteração a um ficheiro do upstream é mínima e leva um comentário `Fossify Connect`
no próprio código, para ser fácil de encontrar num conflito de merge.

| Ficheiro do upstream | Alteração | Porquê | Risco no sync |
|---|---|---|---|
| `gradle.properties` | Novo `CONNECT_APP_ID=pt.familia.connect`; o `APP_ID` original mantém-se | `applicationId` próprio sem mudar o namespace | Baixo |
| `app/build.gradle.kts` | `applicationId` passa a vir de `CONNECT_APP_ID`; placeholder `baseAppId`; APK `connect-*`; dependências dos módulos `connect-*` | Instalação lado a lado com a original; o namespace `org.fossify.phone` mantém R/BuildConfig e evita conflitos | Médio (o ficheiro muda com frequência no upstream) |
| `app/src/main/AndroidManifest.xml` | Os 19 `activity-alias` `.activities.SplashActivity.<Cor>` passam a `${baseAppId}.activities.SplashActivity.<Cor>`; rótulo da aplicação `@string/app_name` | O Commons (`toggleAppIconColor`) monta o nome a partir do applicationId | Médio |
| `app/src/main/res/values/donottranslate.xml` | `app_name` = "Fossify Connect" | Identidade própria | Baixo |
| `app/src/main/kotlin/org/fossify/phone/activities/SplashActivity.kt` | Abre o ecrã simplificado se estiver ligado; caso contrário, a `MainActivity` | É o único ponto de entrada; um ícone só | Baixo |
| `app/src/main/kotlin/org/fossify/phone/activities/CallActivity.kt` | `getStartIntent` pergunta primeiro a `ConnectPhoneBridge` se deve abrir o ecrã de chamada simplificado; o código original passa para `getFossifyStartIntent` | Chamadas telefónicas normais com o ecrã para idosos (Figma "7"/"M7"); conferências e chamadas em espera usam sempre o ecrã da Fossify | Baixo (2 linhas) |
| `app/src/main/kotlin/org/fossify/phone/services/CallService.kt` | Com o aparelho desbloqueado, a chamada recebida abre em ecrã inteiro também quando `ConnectPhoneBridge.wantsFullScreen` (modo simplificado) | Sem isto, o idoso só via uma notificação pequena no topo com "Answer/Decline" | Baixo (1 linha) |
| `app/src/main/kotlin/org/fossify/phone/activities/SimpleActivity.kt` | Durante `super.onCreate` (só aí), `getPackageName()` devolve `org.fossify.phone` | A Fossify Commons mostrava "You are using a fake version of the app" (em inglês, com OK a abrir a loja) por cima do marcador e do ecrã de chamada, sempre que o contador de arranques era múltiplo de 100 (no modo simplificado fica em 0) e ao acaso nos outros casos | Baixo (classe base, 20 linhas) |
| `settings.gradle.kts` | `rootProject.name`; `include` dos módulos `connect-*` | Estrutura modular | Baixo |
| `build.gradle.kts` | Plugin `com.android.library` declarado (`apply false`) | Módulos `connect-*` | Baixo |
| `gradle/libs.versions.toml` | Alias `androidLibrary` (mesma versão do AGP); `junit` 4.13.2, **apenas para testes** | Módulos e testes JVM | Baixo |

## Ficheiros novos dentro de `:app`

| Ficheiro | Porquê |
|---|---|
| `app/src/main/kotlin/pt/familia/connect/app/ConnectPhoneBridge.kt` | Ponte entre o `CallManager` da Fossify e o contrato `PhoneCallControl` de `connect-core`. Num pacote próprio, para nunca entrar em conflito com o upstream. |

## Dependências acrescentadas

| Dependência | Onde | Justificação |
|---|---|---|
| `junit:junit:4.13.2` | `testImplementation` de `connect-facetime` | Testes da validação de links. Não vai no APK. |

| Atkinson Hyperlegible (Braille Institute) | `connect-core/src/main/res/font` | Letra desenhada para baixa visão. Ficheiros de letra com licença SIL OFL 1.1 (`connect-core/licenses/`), compatível com distribuição numa app GPL. Não é uma biblioteca de código. |

Não há dependências de execução (bibliotecas) novas. Os módulos usam só a plataforma Android: `Activity`,
`WebView`, `Keystore`, `ContactsContract`, `Telecom`.

## Comportamento que muda para o utilizador

- Ao abrir a app, aparece o ecrã de fotografias. O cuidador pode desligar isto em
  Configuração → "Abrir sempre no ecrã de fotografias".
- A Fossify Phone completa (marcador, histórico, favoritos, definições, bloqueio, marcação
  rápida) está sempre no botão **Telefone**. Não foi removida nenhuma funcionalidade.
- No modo simplificado, as chamadas **telefónicas** (recebidas e feitas) abrem o ecrã para
  idosos: Atender/Rejeitar enormes, Altifalante, Microfone, volume e Desligar. "Teclado e mais
  opções" abre o ecrã completo da Fossify. Conferências e segunda chamada usam sempre o ecrã da
  Fossify.

## Avisos conhecidos herdados do Commons

- `BaseSimpleActivity` mostra de vez em quando um aviso de "app modificada" quando o
  packageName não começa por `org.fossify.`. Só aparece nos ecrãs originais da Fossify
  (botão Telefone), nunca nos ecrãs simplificados, que não herdam de `BaseSimpleActivity`.
  Não foi alterado, para não mexer no Commons.
- `appLaunched()`, no ramo de migração de ícones de versões antigas, monta
  `<applicationId>.activities.SplashActivity` sem `try/catch`. Numa instalação nova esse ramo
  nunca corre (`appRunCount == 0`). Fica registado para os testes de atualização.
