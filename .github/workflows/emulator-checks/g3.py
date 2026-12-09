"""G3 — Passkeys (API 37 only): the steps of emulator-checks design §3, in order.

Setup: Ready.
"""

import setup
from steps import Step

SETUP = setup.READY

STEPS = [
    Step(1, ["277"], "Attestation is off after installation"),
    Step(2, ["406", "2", "3", "13"],
         "Register and sign in: one prompt, Software pill, red chip, the sign counter goes up"),
    Step(3, ["265", "330"], "No Favicon line, the KeltKey chip; the browser titles; no app-list download"),
    Step(4, ["266", "267"], "The Snackbar after a new passkey, Missing site icons, its choices and end conditions"),
    Step(5, ["6", "12"], "webauthn.io shows device bound credential and device-bound passkey"),
    Step(6, ["4"], "Registering the same account again is refused"),
    Step(7, ["26", "181"],
         "Attestation off: direct gives decision=SETTING_OFF; switch and label toggle; survives a force-stop"),
    Step(8, ["407"],
         "Attestation on: direct and none answer none with the all-zero AAGUID; no Attested pill; off again"),
    Step(9, ["29", "31", "32", "33"],
         "List rows, the detail card, pill explanations, back and scroll position, rotation, live update"),
    Step(10, ["41"], "Rename"),
    Step(11, ["268", "45"], "A tap on the chip asks; Cancel downloads nothing; Download brings the icon"),
    Step(12, ["47", "48"], "In-flight behaviour; the whole chip is the touch target; the largest font size"),
    Step(13, ["46"], "Airplane mode: a refresh fails and leaves the icon unchanged"),
    Step(14, ["269"], "The confirmation off and on again"),
    Step(15, ["53", "54", "55"],
         "Move to the trash, the trashed passkey's card, restore, search with trashed passkeys"),
    Step(16, ["56"], "Delete now with the fingerprint: cancel, lock during the prompt, rotation, confirm"),
    Step(17, ["57"], "A passkey in the trash is not offered for sign-in; restored, it is"),
    Step(18, ["58"], "Re-registering a trashed passkey's account: cancelled keeps it, confirmed replaces it"),
    Step(19, ["66"], "Repeated quick swipes: no flapping"),
    Step(20, ["64"], "RTL pass of the list, the detail screen and the trash"),
]
