"""G5 — TOTP codes: the steps of emulator-checks design §3, in order.

Setup: Ready.
"""

import setup
from steps import Step

SETUP = setup.READY

STEPS = [
    Step(1, ["408", "134"], "Typed codes for SHA-1, SHA-256 and SHA-512 are saved in software and match oathtool"),
    Step(2, ["137", "274"], "The typing form's validation; a typed domain downloads nothing"),
    Step(3, ["141", "221"], "Showing a code: open and close rules, Last used, a bar on every row"),
    Step(4, ["142", "143", "144"], "Rotation and Home with an open row; FLAG_SECURE; the clipboard cleared",
         feasibility="F5"),
    Step(5, ["130"], "Each view keeps its own search text; empty after a force-stop"),
    Step(6, ["132", "133", "215"],
         "The camera permission at once; a scanned code reaches the check screen; Confirm saves it",
         feasibility="F4"),
    Step(7, ["247"], "Camera, multi-part export", feasibility="F4"),
    Step(8, ["132"], "Permission denied for good: + opens the text screen, Open camera settings; then granted again",
         feasibility="F4"),
    Step(9, ["154", "156", "140"], "From the gallery; refused pictures; refused QR codes"),
    Step(10, ["157", "158"], "One shared image; several; 21 refused"),
    Step(11, ["159", "219"], "Links; a link code through the check screen"),
    Step(12, ["136", "218"],
         "Expiry, cancelled prompt, cancel, back, Home, force-stop; the PIN; a switch to the browser"),
    Step(13, ["245", "246", "138"], "The import screen from a link; nothing to import; a Google Authenticator export"),
    Step(14, ["248", "250", "251"],
         "Pictures and shares into one import; rotation and Home during the prompt; replaced exports"),
    Step(15, ["278", "275", "147"], "Code saved with an image parameter; Edit domain; the management screen"),
    Step(16, ["306", "307", "308", "400"],
         "Private hosts, a port other than 443, a private image host, hosts not globally reachable"),
    Step(17, ["161", "166", "148", "244"],
         "Origins and pills, the copies box, sorting and duplicates, the saved code in view"),
    Step(18, ["145"], "The codes trash"),
    Step(19, ["182", "183", "184"], "TOTP codes off and on; shares and links while off; Start view"),
    Step(20, ["150"], "RTL pass of the Codes view, open rows, the check screen"),
]
