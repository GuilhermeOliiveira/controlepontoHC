# ControlePontoHC

Plataforma multiplataforma (**Android nativo** em Kotlin/Jetpack Compose e **Web** em React/TypeScript) sincronizada em tempo real via **Supabase** para controle diário de ponto, banco de horas quadrimestral, gestão de férias e importação/exportação de planilhas `.xlsx` e `.csv`.

- **Versão Android atual:** `2.2.0` (`versionCode = 4`)
- **Web em produção (Firebase Hosting):** `https://controlepontohc.web.app`

---

## Funcionalidades

### Ponto Diário e Jornadas
- **Sincronização em nuvem (Supabase) + modo offline (Android)**: edição instantânea com persistência local e fila de pendências para envio quando a conexão retornar (`PendingSyncHighlightBanner`).
- **Edição por dia e tipos de jornada**: registro de *Entrada*, *Início do Almoço*, *Fim do Almoço*, *Saída*, observações e status (*Normal*, *Atestado*, *Feriado*, *Folga*, *Home Office*). Feriados e atestados reduzem automaticamente a meta mensal esperada.
- **Preenchimento em lote e horários padrão**: configuração de horários padrão por usuário com preenchimento rápido dos dias úteis vazios.

### Banco de Horas (Aba Extras — Ciclos de 4 Meses)
- **Ciclos quadrimestrais automáticos**:
  - **1º Ciclo:** Fevereiro a Maio (fecha e remunera/zera na virada de Maio para Junho).
  - **2º Ciclo:** Junho a Setembro (fecha e remunera/zera na virada de Setembro para Outubro).
  - **3º Ciclo:** Outubro a Janeiro (fecha e remunera/zera na virada de Janeiro para Fevereiro).
- **UI/UX em duas visões (`Ciclo atual` e `Histórico anual`)**: saldo consolidado do ciclo vigente, extras (`+`), saídas (`−`), progresso do ciclo, aviso de fechamento/pagamento e meses clicáveis para abrir diretamente na aba **Ponto**.

### Importação & Exportação de Planilhas
- **Exportação `.xlsx` fiel ao modelo (`XlsxExporter`)**: gera planilhas preservando layout, estilos, imagens e fórmulas diretamente no XML do pacote ZIP.
- **Importação de Planilha de Horas `.xlsx` (`XlsxImporter` / `xlsxImporter.ts`)**: aceita qualquer nome de arquivo, lê os registros do mês e preenche o app automaticamente após pré-visualização.
- **Importação da Catraca `.csv` (`TurnstileCsvImporter` / `turnstileCsv.ts`)**: extrai automaticamente a primeira entrada e a última saída de cada dia.

### Autenticação, Lembretes e Atualizações OTA
- **Login e sessão fluida**: suporte a e-mail/senha, recuperação de senha, cadastro com confirmação e login com Google (incluindo deep link `controlepontohc://login-callback` no Android) + tela animada de restauração de sessão no app (`SessionLoadingScreen`).
- **Lembretes de ponto (Android)**: notificações locais **5 minutos antes** do horário padrão de entrada e de saída, ignorando fins de semana e períodos de férias (`PontoReminderScheduler`).
- **Atualizações automáticas OTA (Android)**: verificação automática na abertura do app (inclusive antes do login) consultando `https://controlepontohc.web.app/updates/version.json`, pré-validação HTTPS do arquivo, download do APK no bucket público `app-updates` do **Supabase Storage** para a pasta `Downloads` e abertura do instalador do sistema (`AppUpdateManager`).

---

## Stack & Arquitetura

### Android (`app/`)
- **Linguagem & UI**: Kotlin + Jetpack Compose + Material 3 (`minSdk = 26`, `targetSdk = 36`)
- **Arquitetura**: MVVM (`StateFlow` / `SharedFlow`)
- **Backend SDK**: Supabase Kotlin (`supabase-kt`: Auth + Postgrest) + Ktor Android
- **Build**: Gradle `9.1.0` + Android Gradle Plugin

### Web (`web/`)
- **Framework**: React + TypeScript + Vite (`vite build`) + Tailwind CSS
- **Backend & Hosting**: `@supabase/supabase-js` + Firebase Hosting (`controlepontohc.web.app`)
- **Testes**: Vitest (`vitest run`)

---

## Estrutura do Projeto

```text
├── app/src/main/
│   ├── AndroidManifest.xml
│   ├── assets/planilha_template.xlsx              # Modelo oficial preservado
│   └── kotlin/com/example/meuprojeto/
│       ├── MainActivity.kt                        # Entry point e deep links OAuth/OTA
│       ├── data/                                  # Modelos, Supabase, CSV/XLSX import & export
│       ├── notifications/                         # Lembretes 5 min antes (AlarmManager + BootReceiver)
│       ├── updates/                               # Verificação, download e instalação OTA do APK
│       └── ui/                                    # Telas Compose (Auth, Loading, Ponto, Extras, Férias, Perfil)
├── web/
│   ├── public/updates/version.json                # Manifesto OTA apontando para o Supabase Storage
│   └── src/
│       ├── components/                            # Páginas e shell da aplicação Web
│       └── lib/                                   # Supabase, cálculos, importadores e exportador .xlsx
├── Teste/
│   ├── unit/com/example/meuprojeto/               # Testes unitários JVM (Android)
│   └── web/                                       # Testes unitários Web (Vitest)
├── APK/                                           # Saída local ignorada pelo Git (ControlePontoHC.apk)
├── supabase_schema.sql                            # Tabelas, RLS, bucket público app-updates e reload PostgREST
└── firebase.json                                  # Configuração do Firebase Hosting (web/dist)
```

---

## Como Executar, Testar e Publicar

### 1. Configurar o Supabase
Execute o script completo [supabase_schema.sql](file:///c:/Projetos/MeuProjeto/supabase_schema.sql) no **SQL Editor** do Supabase. Ele cria/atualiza as tabelas (`profiles`, `time_records`, `vacations`), políticas RLS e o bucket público **`app-updates`** no Storage.

### 2. Android (Testes e APK)
```powershell
# Rodar testes unitários (em Teste/unit/)
.\gradlew.bat testDebugUnitTest

# Gerar APK de debug
.\gradlew.bat assembleDebug
```
O APK é gerado em `app/build/outputs/apk/debug/app-debug.apk` (copiado para `APK/ControlePontoHC.apk` para distribuição).

### 3. Web (Testes, Build e Deploy no Firebase Hosting)
```powershell
Set-Location web
npx vitest run
npm run build
Set-Location ..
npx -y firebase-tools@latest deploy --only hosting --project controlepontohc --non-interactive
```

### 4. Publicar nova versão OTA do APK Android
1. Incremente `versionCode` e `versionName` em `app/build.gradle.kts` e gere o novo `APK/ControlePontoHC.apk`.
2. Faça upload do `ControlePontoHC.apk` no bucket público **`app-updates`** do Supabase Storage (substituindo o arquivo anterior).
3. Atualize `versionCode`, `versionName`, `apkUrl` (com `?v=<versao>`) e `releaseNotes` em `web/public/updates/version.json` e publique o Firebase Hosting.
