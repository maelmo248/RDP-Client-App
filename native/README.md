# Moteur RDP (FreeRDP)

L'appli utilise **FreeRDP 3** (open source, licence Apache 2.0), le même moteur que le client
officiel aFreeRDP. Il est écrit en C et se présente sous forme de bibliothèques `.so`, à placer dans
`app/src/main/jniLibs/<architecture>/`. Elles ne sont pas dans le dépôt (environ 76 Mo).

Tant qu'elles sont absentes, l'appli se lance normalement (liste, ajout d'ordinateurs, réglages)
mais affiche « Moteur RDP non installé » au moment de se connecter.

## Méthode simple (recommandée) : récupérer les bibliothèques déjà compilées

F-Droid compile et signe l'appli officielle aFreeRDP à partir du code source de FreeRDP.
Un APK étant une archive ZIP, ses bibliothèques peuvent être réutilisées telles quelles.
Le script s'occupe de tout (Windows, macOS ou Linux, Python 3.8+) :

```
python native/get-freerdp-libs.py              # téléphones (arm64-v8a)
python native/get-freerdp-libs.py --emulator   # + émulateur Android Studio (x86_64)
python native/get-freerdp-libs.py --all        # arm64-v8a, armeabi-v7a, x86_64
```

Le pont Java (`LibFreeRDP.java`) correspond à **FreeRDP 3.34.1**. Pour changer de version,
mets à jour les adresses dans le script et vérifie que les fonctions natives n'ont pas changé.

## Méthode avancée : compiler FreeRDP soi-même

Le script `native/build-freerdp.sh` télécharge le NDK Android et FreeRDP, puis compile le tout
(OpenSSL inclus). Il faut Linux, macOS ou WSL sous Windows :

```
sudo apt install -y build-essential cmake ninja-build pkg-config perl git curl unzip python3
bash native/build-freerdp.sh                    # arm64-v8a et x86_64
ABIS="arm64-v8a armeabi-v7a" bash native/build-freerdp.sh
```

Cette compilation désactive FFmpeg/OpenH264 (H.264), Opus et les images du presse-papiers pour
rester simple ; ils se réactivent avec les options `-DWITH_...=ON` du script.
