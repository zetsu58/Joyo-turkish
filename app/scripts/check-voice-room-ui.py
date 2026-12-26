#!/usr/bin/env python3
"""Static preflight for JOYO voice-room Compose UI wiring.

These checks inspect source contracts only; they do not compile Compose or
replace emulator, two-device, LiveKit, accessibility, or backend tests.
"""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "app/src/main/java/com/example/ui/screens/VoiceRoomsScreen.kt"
text = SOURCE.read_text(encoding="utf-8") if SOURCE.is_file() else ""
checks = []

def check(name, condition, detail):
    checks.append((name, bool(condition), detail))

checks_spec = [
    ("active room composable", "fun ActiveVoiceRoomScreen(" in text, "Active voice-room screen is present"),
    ("back minimizes room", "BackHandler(onBack = onMinimizeRoom)" in text, "System back keeps the session minimized"),
    ("explicit leave control", 'testTag("voice_room_leave_button")' in text, "Leave action has a stable test tag"),
    ("audio route control", 'testTag("voice_room_audio_route_button")' in text, "Audio output selector is exposed"),
    ("bluetooth route icon", "AudioOutputRoute.BLUETOOTH" in text, "Bluetooth output is represented"),
    ("earpiece route icon", "AudioOutputRoute.EARPIECE" in text, "Earpiece output is represented"),
    ("participant management", 'testTag("voice_room_participants_button")' in text, "Participant/request sheet has a stable test tag"),
    ("moderation refresh", "onRefreshModerationActions()" in text, "Moderation data refreshes when an authorized manager opens the sheet"),
    ("room information dialog", 'testTag("voice_room_info_button")' in text, "Room information and rules entry exists"),
    ("PK entry", 'testTag("voice_room_pk_button")' in text, "PK entry has a stable test tag"),
    ("room plugins entry", 'testTag("voice_room_plugins_button")' in text, "Room plugins entry has a stable test tag"),
    ("minimize entry", 'testTag("voice_room_minimize_button")' in text, "Room minimize action has a stable test tag"),
    ("server audio state display", "liveAudioConnected && liveAudioMicEnabled" in text, "Connected/mic-enabled state is distinguished"),
    ("seat grid chunking", "seats.chunked(4)" in text, "Seats are arranged in four-column rows"),
    ("seat stable identity", 'testTag("voice_seat_${seat.seatIndex}")' in text, "Each seat has a deterministic test tag"),
    ("host/moderator seat controls", "(isCurrentUserHost || isCurrentUserMod) && !seat.isHostSeat" in text, "Only host/moderator UI exposes non-host seat management"),
    ("hidden identity label", '"Gizli Kişi"' in text, "Hidden room identity has a generic display label"),
    ("verified marker respects identity", "if (showIdentity && seat.isVerifiedBiometric)" in text, "Verification marker is not exposed for hidden identities"),
    ("listener speak request", 'testTag("room_request_speak_button")' in text, "Listeners have a microphone request action"),
    ("self mute control", 'testTag("room_self_mute_button")' in text, "Current speaker has a self-mute control"),
    ("chat input limit", "if (it.length <= 280) chatInput = it" in text, "Room chat input is capped at 280 characters"),
    ("chat trims before send", "val message = chatInput.trim()" in text and "onSendMessage(message)" in text, "Whitespace is trimmed before dispatch"),
    ("chat rejects blank content", "if (message.isNotEmpty())" in text, "Whitespace-only messages are not dispatched"),
    ("chat send disabled when blank", "enabled = chatInput.isNotBlank()" in text, "Send action is disabled for blank input"),
    ("gift sheet balance source", "coinBalance = wallet.coinBalance" in text, "Gift sheet uses wallet balance supplied by app state"),
]
for item in checks_spec:
    check(*item)

failed = [item for item in checks if not item[1]]
for name, ok, detail in checks:
    print(f'{"PASS" if ok else "FAIL"} {name}: {detail}')
print(f"\\n{len(checks) - len(failed)}/{len(checks)} checks passed")
sys.exit(1 if failed else 0)
