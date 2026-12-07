# ControlePontoHC

Aplicativo Android nativo desenvolvido em **Kotlin** e **Jetpack Compose** para registro rápido de ponto diário e exportação automatizada para planilha `.xlsx`, preservando integralmente a formatação, estilos, imagens e fórmulas do documento modelo.

## Funcionalidades

- **Batida rápida de ponto ("Hoje")**: botão contextual que registra automaticamente o horário atual na sequência *Entrada → Início do Almoço → Fim do Almoço → Saída*, com barra de progresso da jornada e feedback tátil.
- **Edição e observações por dia**: editor em *ModalBottomSheet* com `TimePicker` de 24h, cálculo de total em tempo real, remoção individual de horários e chips rápidos (*Atestado*, *Feriado*, *Folga*, *Home Office*).
- **Preenchimento em lote**: definição de horários padrão configuráveis e preenchimento automático de todos os dias úteis vazios do mês.
- **Indicadores e filtros**: total mensal de horas, dias lançados, média diária e filtros (*Todos*, *Lançados*, *Pendentes*).
- **Exportação `.xlsx` sem perda de layout**:
  - Salvar diretamente no armazenamento do dispositivo via *Storage Access Framework* (SAF).
  - Compartilhar via `FileProvider` (WhatsApp, e-mail, Drive, etc.).
  - Manipulação direta de XML dentro do pacote ZIP (`java.util.zip`), sem dependências pesadas como Apache POI.
- **Tema claro e escuro**: suporte completo a Light/Dark Mode com contraste WCAG AA (`>= 4.5:1`), fonte *Plus Jakarta Sans* com algarismos tabulares (`tnum`) e ícones vetoriais consistentes.

## Stack & Arquitetura

- **Linguagem**: Kotlin `2.3.20` (JVM Toolchain 17)
- **UI**: Jetpack Compose + Material 3 (`androidx.compose.material3`)
- **Arquitetura**: MVVM unidirecional (`StateFlow` + `SharedFlow`)
- **Persistência local**: JSON com `kotlinx-serialization-json` em armazenamento interno (`filesDir/ponto/`)
- **Exportação de planilhas**: `XlsxExporter` em Kotlin puro (`ZipInputStream` / `ZipOutputStream` + substituição pontual de células em `sheet1.xml` e `workbook.xml`)
- **Build**: Gradle `9.1.0` + Android Gradle Plugin `9.0.1` (`minSdk = 26`, `targetSdk = 36`)

## Estrutura do Projeto

```text
├── app/src/main/
│   ├── assets/planilha_template.xlsx        # Modelo original preservado
│   ├── kotlin/com/example/meuprojeto/
│   │   ├── MainActivity.kt                  # Entry point Edge-to-Edge
│   │   ├── data/
│   │   │   ├── model.kt                     # DayRecord, MonthRecord, DefaultTimes, TimeUtils
│   │   │   ├── PontoRepository.kt           # Persistência local em JSON
│   │   │   └── XlsxExporter.kt              # Exportador .xlsx byte-preserving
│   │   └── ui/
│   │       ├── PontoViewModel.kt            # Estado e regras de negócio
│   │       ├── PontoScreen.kt               # Tela principal e barra superior
│   │       ├── PontoComponents.kt           # Card Hoje, KPIs, filtros e lista
│   │       ├── PontoDialogs.kt              # BottomSheet de edição e diálogos
│   │       ├── icons/PontoIcons.kt          # Ícones vetoriais estilo Lucide
│   │       └── theme/                       # Color, Theme, Type (Plus Jakarta Sans)
│   └── res/                                 # Fontes, ícones adaptativos e FileProvider
└── Teste/unit/com/example/meuprojeto/       # Testes unitários JVM (TimeUtilsTest, XlsxExporterTest)
```

## Como executar e testar

### Pré-requisitos
- JDK 17+ (`JAVA_HOME`)
- Android SDK (`ANDROID_HOME`, Platform 36, Build-Tools 36)

### Testes unitários
```powershell
.\gradlew.bat testDebugUnitTest
```

### Gerar APK de debug
```powershell
.\gradlew.bat assembleDebug
```
O APK será gerado em `app/build/outputs/apk/debug/app-debug.apk`.
