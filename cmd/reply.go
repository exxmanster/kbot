package cmd

import (
	"fmt"
	"strings"
	"time"

	telebot "gopkg.in/telebot.v4"
)

// botCommands is the menu shown in Telegram next to the input field.
var botCommands = []telebot.Command{
	{Text: "start", Description: "Say hi and show what I can do"},
	{Text: "help", Description: "List commands"},
	{Text: "version", Description: "Show bot version"},
	{Text: "ping", Description: "Check that the bot is alive"},
	{Text: "uptime", Description: "How long the bot has been running"},
}

const helpText = `I'm Kbot, a small Telegram bot written in Go.

Commands:
/start   – say hi
/help    – this list
/version – bot version
/ping    – pong
/uptime  – how long I've been running

Send me text, a photo, a sticker, a file, a voice message or a location – I'll tell you what I got.`

// textReply decides how the bot answers a plain text message.
func textReply(text, version string) string {
	t := strings.ToLower(strings.TrimSpace(text))
	switch t {
	case "hello", "hi":
		return fmt.Sprintf("Hello, I'm Kbot %s!", version)
	case "привіт":
		return fmt.Sprintf("Привіт! Я Kbot %s.", version)
	case "ping":
		return "pong"
	case "?":
		return helpText
	}
	return "You said: " + strings.TrimSpace(text)
}

// messageKind names what a user sent, for the log.
func messageKind(m *telebot.Message) string {
	switch {
	case m == nil:
		return "update"
	case m.Photo != nil:
		return "photo"
	case m.Sticker != nil:
		return "sticker"
	case m.Document != nil:
		return "file"
	case m.Voice != nil:
		return "voice"
	case m.Location != nil:
		return "location"
	case strings.HasPrefix(m.Text, "/"):
		return "command"
	case m.Text != "":
		return "text"
	}
	return "other"
}

// uptimeReply answers /uptime. After a rollout it shows that a fresh pod is running.
func uptimeReply(up time.Duration, version string) string {
	return fmt.Sprintf("Up for %s (kbot %s)", humanDuration(up), version)
}

// humanDuration formats a duration as days, hours, minutes and seconds,
// keeping the two largest non-zero units: "45s", "3m 12s", "2h 5m", "4d 1h".
func humanDuration(d time.Duration) string {
	if d < time.Second {
		return "0s"
	}
	s := int64(d / time.Second)
	units := []struct {
		n    int64
		name string
	}{{s / 86400, "d"}, {s % 86400 / 3600, "h"}, {s % 3600 / 60, "m"}, {s % 60, "s"}}
	var parts []string
	for _, u := range units {
		if len(parts) == 0 && u.n == 0 {
			continue
		}
		parts = append(parts, fmt.Sprintf("%d%s", u.n, u.name))
		if len(parts) == 2 {
			break
		}
	}
	for len(parts) > 1 && strings.HasPrefix(parts[len(parts)-1], "0") {
		parts = parts[:len(parts)-1]
	}
	return strings.Join(parts, " ")
}

// humanSize formats a file size in bytes for chat replies.
func humanSize(b int64) string {
	const unit = 1024
	if b < unit {
		return fmt.Sprintf("%d B", b)
	}
	div, exp := int64(unit), 0
	for n := b / unit; n >= unit; n /= unit {
		div *= unit
		exp++
	}
	return fmt.Sprintf("%.1f %cB", float64(b)/float64(div), "KMGT"[exp])
}
