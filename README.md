<p align="center">
  <img src="docs/images/banner.svg" alt="Volume Boost+ — Amplificador e Equalizador Global" width="100%" />
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Versão-3.0-FF0033?style=for-the-badge&logo=android&logoColor=white" alt="Versão 3.0" />
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026–34)-00E676?style=for-the-badge&logo=android&logoColor=0F0F0F" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Android%20TV-Leanback%20%2F%20D--Pad-4FC3F7?style=for-the-badge&logo=googleplay&logoColor=0F0F0F" alt="Android TV" />
  <img src="https://img.shields.io/badge/Java%20Puro-Zero%20Dependências-FFB300?style=for-the-badge&logo=openjdk&logoColor=0F0F0F" alt="Java Puro" />
  <img src="https://img.shields.io/badge/APK-~41%20KB-7C4DFF?style=for-the-badge&logo=files&logoColor=white" alt="APK 41 KB" />
  <img src="https://img.shields.io/badge/AudioFX-Sessão%20Global%200-1B1B1E?style=for-the-badge&labelColor=FF0033" alt="Sessão Global 0" />
</p>

<p align="center">
  <a href="https://github.com/MarkMartinns/projector-booster/releases/download/v3.0/projector-boost-v3.0.apk">
    <img src="https://img.shields.io/badge/⬇%20Baixar%20APK-Volume%20Boost%2B%20v3.0%20(41%20KB)-FF0033?style=for-the-badge&logo=android&logoColor=white" alt="Baixar APK Volume Boost+ v3.0" />
  </a>
  &nbsp;
  <a href="https://github.com/MarkMartinns/projector-booster/releases/latest">
    <img src="https://img.shields.io/badge/GitHub%20Releases-v3.0%20Latest-00E676?style=for-the-badge&logo=github&logoColor=0F0F0F" alt="Ver Release v3.0" />
  </a>
</p>

<p align="center">
  <a href="#-download-apk">📥 Download</a> &nbsp;•&nbsp;
  <a href="#-destaques">✨ Destaques</a> &nbsp;•&nbsp;
  <a href="#-interface-touch--android-tv">📱 Interface</a> &nbsp;•&nbsp;
  <a href="#-perfis-de-equalização">🎛️ Perfis EQ</a> &nbsp;•&nbsp;
  <a href="#-arquitetura-global-de-áudio">🧠 Arquitetura</a> &nbsp;•&nbsp;
  <a href="#-compilação-e-instalação">🛠️ Compilação</a> &nbsp;•&nbsp;
  <a href="#-changelog">📜 Changelog</a>
</p>

---

> [!IMPORTANT]
> **Atuação verdadeiramente global:** o **Volume Boost+** conecta `LoudnessEnhancer`, `Equalizer`, `BassBoost` e `Virtualizer` diretamente à **saída global de áudio do sistema (`audioSession = 0`)** com prioridade máxima (`Integer.MAX_VALUE`) e um **Watchdog Anti-Sobrescrita** — garantindo que sua equalização e amplificação se sobreponham a **todos os apps do dispositivo** (YouTube, IPTV, filmes, Spotify, jogos e sistema).

---

## ✨ Destaques

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>🔴 Amplificador Global (até +300%)</h3>
      Ganho contínuo de <code>0%</code> a <code>+300%</code> (<code>+30.0 dB</code>) com feedback háptico, níveis visuais coloridos (<code>MODERADO</code>, <code>ALTO</code>, <code>ULTRA</code>) e atalhos rápidos animados (<code>0%</code>, <code>+100%</code>, <code>+200%</code>, <code>+300%</code>).
    </td>
    <td width="50%" valign="top">
      <h3>🟢 Equalizador Global Dominante</h3>
      Detecta automaticamente as bandas reais do hardware (ex.: <code>60 Hz</code> a <code>14 kHz</code>, <code>±15 dB</code>), desenha a <b>curva Bézier em tempo real</b> e mantém o perfil ativo em todo o aparelho mesmo ao alternar entre apps.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>🟡 Bass Boost + Efeito Espacial</h3>
      Controles dedicados de <b>Reforço de Graves</b> (<code>0–100%</code>) e <b>Surround / Virtualizer</b> (<code>0–100%</code>) integrados à sessão global <code>0</code>, exibidos dinamicamente conforme o suporte do aparelho.
    </td>
    <td width="50%" valign="top">
      <h3>🔵 Watchdog Anti-Sobrescrita</h3>
      Monitora <code>AudioPlaybackCallback</code>, <code>AudioDeviceCallback</code>, sessões de áudio e perda de controle/desativação — retomando o equalizador instantaneamente ao trocar entre alto-falante, Bluetooth, HDMI ou fone.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>📺 Touch + Controle Remoto (D-Pad)</h3>
      Interface escura Material nativa com <b>anel de foco visível</b>, sliders horizontais amigáveis ao direcional da TV/projetor e layout responsivo centralizado (<code>640dp</code> máx. em telas grandes).
    </td>
    <td width="50%" valign="top">
      <h3>⚡ Ultra Leve &amp; Boot Automático</h3>
      Compilado em <b>Java puro</b> direto sobre o Android SDK, sem bibliotecas pesadas, sem anúncios e com apenas <b>~41 KB</b>. Restaura automaticamente suas preferências após reiniciar o aparelho.
    </td>
  </tr>
</table>

---

## 📱 Interface (Touch + Android TV / Projetor)

<p align="center">
  <img src="docs/images/ui-showcase.svg" alt="Visualização da Interface Volume Boost+ v3.0 no Smartphone e Android TV" width="100%" />
</p>

> [!TIP]
> **Combinação inteligente de Boost + Equalizador:** quando você ativa os dois recursos ao mesmo tempo, o `BoostService` calcula o *headroom* disponível acima da banda mais alta do seu perfil — aplicando o reforço extra de volume **sem achatar nem distorcer o desenho da sua equalização**.

---

## 🎛️ Perfis de Equalização

O motor [`EqPreset.java`](src/com/local/projectorboost/EqPreset.java) utiliza **interpolação logarítmica de frequência**, adaptando automaticamente qualquer perfil ao número real de bandas suportado pelo seu smartphone, tablet, projetor ou Android TV.

<p align="center">
  <img src="docs/images/eq-presets.svg" alt="Curvas de Frequência dos Perfis de Equalização" width="100%" />
</p>

| Perfil | 60 Hz | 230 Hz | 910 Hz | 3.6 kHz | 14 kHz | Bass Boost | Surround | Ideal para |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :--- |
| ⚪ **Plano** | `0.0 dB` | `0.0 dB` | `0.0 dB` | `0.0 dB` | `0.0 dB` | `0%` | `0%` | Referência neutra / zerar ajustes |
| 🔴 **Cinema** | `+5.5 dB` | `+2.5 dB` | `+3.0 dB` | `+4.5 dB` | `+5.5 dB` | `45%` | `35%` | Filmes, séries e projetores |
| 🟠 **Graves+** | `+11.0 dB` | `+7.0 dB` | `+1.0 dB` | `+1.5 dB` | `+2.5 dB` | `80%` | `15%` | Impacto máximo nos sub-graves |
| 🟢 **Voz** | `-3.5 dB` | `+0.5 dB` | `+7.0 dB` | `+8.0 dB` | `+2.5 dB` | `0%` | `10%` | Diálogos baixos, podcasts e YouTube |
| 🟣 **Rock** | `+7.0 dB` | `+3.0 dB` | `-1.5 dB` | `+4.5 dB` | `+7.5 dB` | `40%` | `20%` | Guitarras, bateria e presença |
| 🩷 **Pop** | `-1.0 dB` | `+3.5 dB` | `+5.5 dB` | `+4.0 dB` | `-1.0 dB` | `25%` | `20%` | Vocais brilhantes e equilíbrio musical |
| 🟡 **Eletrônica** | `+8.5 dB` | `+4.5 dB` | `0.0 dB` | `+3.5 dB` | `+7.0 dB` | `65%` | `30%` | Graves profundos e agudos cristalinos |
| 🔵 **Noturno** | `-5.5 dB` | `-1.5 dB` | `+5.0 dB` | `+6.0 dB` | `+1.5 dB` | `0%` | `0%` | Assistir à noite com voz clara e menos grave |
| 🎨 **Personalizado** | *Livre* | *Livre* | *Livre* | *Livre* | *Livre* | *Livre* | *Livre* | Ativado automaticamente ao mover qualquer banda |

---

## 🧠 Arquitetura Global de Áudio

<p align="center">
  <img src="docs/images/architecture.svg" alt="Arquitetura do Pipeline Global de Áudio — Sessão 0" width="100%" />
</p>

### Estrutura do Projeto

```text
projector-booster/
├── AndroidManifest.xml                  # v3.0 (minSdk 26 / targetSdk 34, Leanback + FGS mediaPlayback)
├── build.ps1                            # Pipeline automatizado: aapt2 → javac → d8 → zipalign → apksigner
├── docs/images/                         # Artes vetoriais e diagramas do README
├── res/
│   ├── drawable/                        # Ícone adaptativo vetorial e banner Android TV (320×180)
│   └── mipmap-anydpi-v26/               # ic_launcher.xml
└── src/com/local/projectorboost/
    ├── MainActivity.java                # UI escura responsiva (Touch + D-pad), sliders 0ms e animações
    ├── BoostService.java                # Serviço em primeiro plano + Motor AudioFX Global + Watchdog
    ├── EqPreset.java                    # 8 perfis + interpolação logarítmica para qualquer hardware
    ├── EqCurveView.java                 # Visualizador customizado da curva Bézier com gradiente neon
    └── BootReceiver.java                # Restauração inteligente pós-boot (só inicia se algo estava ativo)
```

<details>
<summary><b>🔬 Detalhes técnicos do Motor AudioFX &amp; Proteção Anti-Sobrescrita</b></summary>

<br/>

1. **Prioridade Máxima com Fallback Seguro:** ao criar `Equalizer`, `BassBoost` e `Virtualizer` na sessão `0`, o serviço solicita `Integer.MAX_VALUE` e faz fallback automático (`1000` → `0`) caso o driver OEM restrinja valores altos.
2. **Latência Zero na UI:** enquanto o serviço já está rodando no mesmo processo, arrastar sliders ou usar as setas do controle chama `updateBoostLive()` / `updateEqLive()` diretamente em memória (0 ms de IPC), persistindo em `SharedPreferences` com *debounce* de `350 ms` (e flush imediato em `onStopTrackingTouch` / `onPause`).
3. **Watchdog Orientado a Eventos (Zero Consumo em Standby):** sem loops de polling — reage exclusivamente a eventos reais do sistema (`AudioPlaybackCallback`, `AudioDeviceCallback`, `OPEN_AUDIO_EFFECT_CONTROL_SESSION`, `ControlStatusListener` e `EnableStatusListener`) com proteção contra reconexão em cascata (`600 ms` de cooldown).
4. **Compatibilidade Android 13 / 14 (`targetSdk 34`):** usa `ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK` no `startForeground()` e `Context.RECEIVER_EXPORTED` no registro dinâmico do receiver.

</details>

---

## 📥 Download (APK)

<p align="center">
  <a href="https://github.com/MarkMartinns/projector-booster/releases/download/v3.0/projector-boost-v3.0.apk">
    <img src="https://img.shields.io/badge/Download%20Direto-projector--boost--v3.0.apk-FF0033?style=for-the-badge&logo=android&logoColor=white" alt="Download Direto projector-boost-v3.0.apk" />
  </a>
</p>

| Arquivo | Versão | Requisitos | Tamanho | SHA-256 |
| :--- | :---: | :---: | :---: | :--- |
| [**`projector-boost-v3.0.apk`**](https://github.com/MarkMartinns/projector-booster/releases/download/v3.0/projector-boost-v3.0.apk) | `v3.0` (`code 3`) | Android `8.0+` (API 26+) / Android TV | `41,7 KB` | `4a68aeaabf7203bbe53f59831f5b560f0ffc63c9c2378bf37f42712d5e49c78d` |

> [!TIP]
> **Como instalar:** baixe o APK pelo botão acima no seu celular, tablet, projetor ou Android TV, abra o arquivo e permita *"Instalar apps desconhecidos"* se solicitado — ou instale via ADB com `adb install -r projector-boost-v3.0.apk`.

---

## 🛠️ Compilação e Instalação

> [!NOTE]
> **Pré-requisitos:** Android SDK (`platforms/android-34` + `build-tools/35.0.0`), JDK 11+ (ou Android Studio JBR) e sua keystore de assinatura configurada no [`build.ps1`](build.ps1).

### 1. Compilar e assinar o APK

```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1
```

### 2. Instalar ou atualizar via ADB (Celular, Tablet, Projetor ou Android TV)

```powershell
# Atualização direta preservando dados e preferências
adb install -r .\projector-boost.apk

# Abrir o aplicativo imediatamente
adb shell am start -n com.local.projectorboost/.MainActivity
```

<details>
<summary><b>⚙️ Etapas executadas pelo <code>build.ps1</code></b></summary>

1. **`aapt2 compile`** — compila os recursos vetoriais em `res/`.
2. **`aapt2 link`** — gera `R.java` e empacota o manifesto (`android-34`).
3. **`javac --release 11 -Xlint:all,-serial`** — compila os 5 fontes Java com **0 warnings**.
4. **`d8 --min-api 26`** — converte bytecode para `classes.dex`.
5. **`zipalign -p 4`** — otimiza o alinhamento binário do APK.
6. **`apksigner sign & verify`** — assina e valida os certificados do APK final.

</details>

---

## 📜 Changelog

<details open>
<summary><b>🚀 v3.0 — Equalizador Global Dominante</b></summary>

- ✨ Adicionado **Equalizador Global** completo na sessão `0` com prioridade máxima (`Integer.MAX_VALUE`).
- ✨ Adicionados **8 perfis de som** (`Plano`, `Cinema`, `Graves+`, `Voz`, `Rock`, `Pop`, `Eletrônica`, `Noturno`) + `Personalizado` e botão **Zerar**.
- ✨ Adicionado visualizador customizado da curva de frequência em tempo real (`EqCurveView`).
- ✨ Adicionados controles globais de **Reforço de Graves (Bass Boost)** e **Efeito Espacial (Surround)**.
- 🛡️ Implementado **Watchdog Anti-Sobrescrita** para manter a equalização dominante ao alternar apps e saídas de áudio.
- 🎮 Melhorado destaque de foco para controle remoto (D-pad / Android TV) e layout responsivo em telas largas.
- 🔔 Notificação persistente atualizada com status combinado de Boost + Equalizador e toque para abrir o app.

</details>

<details>
<summary><b>🔊 v2.0 — Interface Dark Material &amp; Amplificação +300%</b></summary>

- ✨ Nova interface escura Material com leitura em `%` e `dB`, badges dinâmicos e barra de volume do sistema.
- ✨ Suporte a Android TV (`LEANBACK_LAUNCHER` + `tv_banner.xml`), ícone adaptativo e restauração no boot.

</details>

---

<p align="center">
  <img src="docs/images/footer.svg" alt="Volume Boost+ — MarkMartinns" width="100%" />
</p>
