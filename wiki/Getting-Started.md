# Getting Started

## 1. Install Java 21

RBI Archive needs a Java 21 (or newer) runtime. Any build works: Eclipse Temurin, Microsoft, Zulu, Oracle.

| System | Easiest way |
|---|---|
| Windows | `winget install EclipseAdoptium.Temurin.21.JDK` |
| macOS | `brew install --cask temurin@21` |
| Arch Linux | `sudo pacman -S jdk21-openjdk` |
| Debian / Ubuntu | `sudo apt install openjdk-21-jdk` |

Check with `java -version`. To build from source you also need Maven (`winget install Apache.Maven`,
`brew install maven`, `sudo pacman -S maven`).

## 2. Get the tool

**Option A, the release jar** (no Maven needed): download `rbi.jar` from the
[latest release](https://github.com/Edx-X11/Project-Files/releases) and put it somewhere like `~/tools/`.

**Option B, build it**:

```bash
git clone https://github.com/Edx-X11/Project-Files.git
cd Project-Files
mvn -B package          # compiles, runs the tests, writes target/rbi.jar
```

## 3. Make `rbi` a command (optional)

```bash
# bash / zsh: add to ~/.bashrc or ~/.zshrc
alias rbi='java -jar ~/tools/rbi.jar'
```

```powershell
# PowerShell: add to $PROFILE
function rbi { java -jar "$HOME\tools\rbi.jar" @args }
```

The rest of the wiki writes `rbi`; use `java -jar rbi.jar` if you skipped this step.

## 4. Your first archive

Go to any folder of projects (a Unity project, a modpack, a folder of scripts) and run:

```bash
rbi archive scan
rbi status
```

`scan` creates `.rbi/archive.json` in that folder and guesses a world and department for each file from its
path and name. `status` prints the quarterly report. Then file things properly:

```bash
rbi archive file "Assets/Harborlight/**" --world harborlight --owner redbaa --dept baaboost
rbi archive file "server/**" --world marshintine --dept infra
rbi archive list --world harborlight
```

Add `.rbi/` to that project's `.gitignore` if it's a git repository: the index changes on every scan.

## 5. Your first survey

```bash
rbi seed info "Marshintine"               # text seeds work like in the game
rbi seed structures 12345 --type village --radius 1500 --tp
rbi seed world "C:\Users\you\AppData\Roaming\.minecraft\saves\My World"
```

## 6. The dashboard

```bash
rbi serve            # then open http://127.0.0.1:8080
```

It is read-only and listens on your computer only. Stop it with Ctrl+C.

## Replit

Import the repository into Replit and press **Run**: it builds the jar and prints the status report. Use the
Shell tab for everything else (`java -jar target/rbi.jar help`). The dashboard stays on 127.0.0.1 there, so it
isn't published on your Repl's public URL.

## Colours

Output uses the RBI dusk palette when your terminal supports colour. `--no-color` or `NO_COLOR=1` turns it
off; `--color` forces it on (useful when piping to `less -R`).

## Troubleshooting

| Problem | Fix |
|---|---|
| `UnsupportedClassVersionError` | Your `java` is older than 21. Check `java -version`, and `JAVA_HOME`. |
| "There's no archive in ... yet" | Run `rbi archive scan` first, or pass `--root path/to/archive`. |
| Weird characters in tables on Windows | Use Windows Terminal, or run `chcp 65001` first. |
| `seed world` says the seed isn't in `level.dat` | Minecraft 26.1+ moved it to `data/minecraft/world_gen_settings.dat`. Point at the world folder, not the file. |
