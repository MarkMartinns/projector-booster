# Volume Boost+ (`projector-booster`)

Aplicativo Android / Android TV (**minSdk 26 / targetSdk 34**) de **amplificação e equalização global de áudio** atuando diretamente na saída global do dispositivo (`audioSession 0`) sobre todos os aplicativos em reprodução.

## Recursos (v3.0)

- **Amplificador Global (`LoudnessEnhancer`)**: ganho de `0%` a `+300%` (`+30.0 dB`), com presets rápidos (`0%`, `+100%`, `+200%`, `+300%`) e preservação de *headroom* quando combinado com o equalizador.
- **Equalizador Global Dominante (`Equalizer` + `BassBoost` + `Virtualizer`)**:
  - Prioridade máxima (`Integer.MAX_VALUE`) na sessão global `0`.
  - **Watchdog anti-sobrescrita** (`AudioPlaybackCallback`, `AudioDeviceCallback`, `ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION`, `setControlStatusListener` e `setEnableStatusListener`) para manter a equalização ativa ao trocar de app ou saída de áudio (alto-falante, Bluetooth, HDMI, fone).
  - Detecção automática das bandas de frequência e faixa de dB reais do hardware.
  - **8 perfis prontos**: `Plano`, `Cinema`, `Graves+`, `Voz`, `Rock`, `Pop`, `Eletrônica` e `Noturno`, além de `Personalizado`.
  - Gráfico animado da curva de frequência em tempo real (`EqCurveView`).
- **Interface Touch + Controle Remoto (D-pad / Leanback)**: pronta para celulares, tablets, projetores e Android TV.
- **Restauração automática no boot** (`BootReceiver`) e serviço em primeiro plano (`mediaPlayback`).

## Build

Requer Android SDK (`platforms/android-34` e `build-tools/35.0.0`) e JDK 11+:

```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1
```

O script compila os recursos com `aapt2`, compila os fontes Java, gera o DEX com `d8`, alinha com `zipalign` e assina o APK com `apksigner`.
