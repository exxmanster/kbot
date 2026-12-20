# kbot

A small Telegram bot written in Go with [cobra](https://github.com/spf13/cobra) and [telebot v4](https://gopkg.in/telebot.v4).

**Try it:** [t.me/dtkbotedu_bot](https://t.me/dtkbotedu_bot)

## What it does

| You send | Kbot answers |
|---|---|
| `/start` | greeting and the list of commands |
| `/help` | the list of commands |
| `/version` | the bot version, e.g. `kbot v1.1.0` |
| `/ping` | `pong` |
| `hello`, `hi`, `привіт` | a greeting with the version |
| `?` | the list of commands |
| any other text | echoes it back: `You said: …` |
| a photo | its size in pixels |
| a sticker | its emoji |
| a file | its name and size |
| a voice message | its duration |
| a location | its coordinates |

## Install

You need Go 1.22+ and a bot token from [@BotFather](https://t.me/BotFather) (`/newbot`).

```bash
git clone https://github.com/exxmanster/kbot.git
cd kbot
make build              # or: go build -o kbot .
```

## Run

The token is read from the `TELE_TOKEN` environment variable. `read -s` keeps it out of your shell history:

```bash
read -s TELE_TOKEN && export TELE_TOKEN
./kbot start
```

Other commands:

```bash
./kbot version          # print the version
./kbot --help           # list commands
make test               # run unit tests
```

## Build for other platforms

Go cross-compiles, so every binary is built natively on any machine, without QEMU or Rosetta:

| Command | Result |
|---|---|
| `make linux` | `dist/kbot-linux-amd64` |
| `make arm` | `dist/kbot-linux-arm64` |
| `make macos` | `dist/kbot-darwin-arm64` (Apple Silicon) |
| `make windows` | `dist/kbot-windows-amd64.exe` |

Any other pair works too: `make build TARGETOS=linux TARGETARCH=386`.

## Docker image

Ready images are on Docker Hub: [`exxman/kbot`](https://hub.docker.com/r/exxman/kbot). The
[Dockerfile](Dockerfile) builds with the Go image from Quay (`quay.io/projectquay/golang`) and follows the
[cross-compilation](https://docs.docker.com/build/building/multi-platform/#cross-compilation) pattern:
the build stage runs on the host's own platform and Go compiles for the target one, so the binary
in the image is native for the target.

```bash
make image              # image for the platform of this Docker host, e.g. linux/arm64 on an Apple Silicon Mac
make image-linux        # linux/amd64
make image-arm          # linux/arm64, runs natively on Apple Silicon Macs
make image-windows      # windows/amd64 on a nanoserver base, see the note below
make push               # push the image to Docker Hub (after docker login)
make clean              # remove binaries and the image (docker rmi)
```

Linux images are tagged `<version>-<arch>`, for example `exxman/kbot:v1.1.0-arm64`. The Windows image adds
the OS: `v1.1.0-windows-amd64`. Run the bot from an image:

```bash
docker run --rm -e TELE_TOKEN exxman/kbot:v1.1.0-arm64
```

All targets use plain `docker build --platform <os>/<arch>`, no buildx. The Windows image can be built
on Linux or macOS, but only a Docker engine with the containerd image store can keep it (the default
since Docker Engine 29; in Docker Desktop: Settings → General → "Use containerd for pulling and storing
images"). Push it with `make push IMAGE_OS=windows IMAGE_ARCH=amd64` and run it on a Windows host in
Windows containers mode.

## Kubernetes

Every [release](https://github.com/exxmanster/kbot/releases) includes a [Helm](https://helm.sh) chart.
The bot reads its token from a Secret, so create the Secret first:

```bash
read -s TELE_TOKEN      # paste the token and press Enter, it is not shown
kubectl create secret generic kbot --from-literal=token="$TELE_TOKEN"
helm install kbot https://github.com/exxmanster/kbot/releases/download/v1.1.0/kbot-0.1.0.tgz
```

Check that the bot has started, then write to it in Telegram:

```bash
kubectl logs deployment/kbot      # kbot v1.1.0 started as @your_bot
```

The chart runs the `amd64` image by default. On `arm64` nodes, for example in a local cluster on an
Apple Silicon Mac, add `--set image.arch=arm64`. All settings are in [helm/values.yaml](helm/values.yaml).

Remove the bot with `helm uninstall kbot` and `kubectl delete secret kbot`.

## Project layout

```
main.go          entry point
cmd/root.go      root cobra command
cmd/kbot.go      `kbot start`: creates the bot and registers handlers
cmd/reply.go     reply logic for text, help text, command menu
cmd/version.go   `kbot version`, set at build time via -ldflags
Makefile         build, cross-builds, images, tests
Dockerfile       multi-platform image: Linux on scratch, Windows on nanoserver
helm/            Helm chart for Kubernetes
```
