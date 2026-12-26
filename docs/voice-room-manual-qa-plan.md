# JOYO Voice Room Manual QA Plan

Status: test cases authored; **not executed**. This plan is for a real Android build on at least one small-screen phone and one larger-screen device. Use test accounts and non-production balances.

## Entry and room lifecycle

1. **Open lobby** — Open the Rooms tab. Expect room cards, category filters, follow filter, and create-room action to render without clipping.
2. **Create an 8-seat room** — Create a room with a title of at least three characters and 8 seats. Expect the room to open and show eight seats.
3. **Create a 48-seat room** — Create a room with 48 seats. Expect all seats to remain reachable by scrolling and no horizontal overflow.
4. **Reject invalid title** — Enter fewer than three non-space characters. Expect room creation to remain disabled.
5. **Join a public room** — Tap a public room card. Expect the active room screen and room title to match the selected room.
6. **Join a locked room** — Tap a password-protected room and submit an incorrect PIN. Expect entry to be denied without exposing the room.
7. **Minimize and restore** — Minimize an active room, navigate to another tab, then restore it. Expect the audio session and room state to remain consistent.
8. **Leave room** — Leave an active room. Expect the active-room screen and mini-player to disappear and seat occupancy to update.

## Seats, microphone, and audio

9. **Take an empty seat** — Tap an available unlocked seat. Expect the current user to occupy exactly that seat.
10. **Leave own seat** — Tap the occupied seat again where permitted. Expect the user to return to listener state.
11. **Request to speak** — As a listener, request a microphone seat. Expect a pending request visible to room staff.
12. **Approve and reject requests** — As host/moderator, approve one request and reject another. Expect only the approved user to receive a seat.
13. **Mute and unmute self** — Toggle the self-microphone control. Expect UI state and actual LiveKit microphone state to agree.
14. **Lock and unlock a seat** — As host/moderator, lock an empty seat and attempt to join it as a listener. Expect the locked seat to reject unauthorized occupancy.
15. **Switch audio route** — Switch speaker/Bluetooth route where available. Expect the selected route indicator to update and audio to remain audible.

## Chat, gifts, and moderation

16. **Send valid chat** — Send a short message. Expect it to appear once, with whitespace trimmed.
17. **Reject blank chat** — Submit whitespace-only input. Expect no message to be sent and no blank chat row to appear.
18. **Chat feed scrolling** — At the bottom of chat, receive a new message. Expect the feed to follow the newest message; scroll upward first and receive another message. Expect the feed not to pull the reader away from older messages.
19. **Gift balance and recipient** — Select a seated recipient and a gift within the test balance. Expect one gift action, the correct recipient, and a balance/history update. Try a gift above the balance and expect it to be disabled.
20. **Moderation permissions and privacy** — Verify host, moderator, and listener permissions separately. Confirm listeners cannot mute/kick/ban others; moderators cannot modify the host or promote another moderator; hidden identities remain masked in seat, participant, chat, and gift-history surfaces.

## Execution record

For each case record: device/model, Android version, app build/commit, test account role, result (PASS/FAIL/BLOCKED), and screenshot or log reference. Do not use production wallets or real payments during QA.
