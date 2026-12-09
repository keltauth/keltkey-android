"""G2 — First start and the gates (I): the steps of emulator-checks design §3, in order.

Setup: D and the probe installed; no screen lock, I not installed.
"""

from steps import Step

SETUP = {"install": ["D"], "probe": True}

STEPS = [
    Step(1, ["404"], "Install I next to D: its own app, label, red disc, System-log line, stub; then uninstall D"),
    Step(2, ["405"], "The red notice at every process start: back, Continue, rotation, a new process, dark mode"),
    Step(3, ["411"], "RTL pass of the notice in ar"),
    Step(4, ["170"], "Without a screen lock only the screen-lock gate; back leaves; reopening shows it again"),
    Step(5, ["171"], "Set screen lock: without a lock the gate stays; a PIN leads to the Welcome page; a fingerprint"),
    Step(6, ["67"],
         "Welcome page; back and a force-stop store nothing; Clear storage brings the notice and Welcome back"),
    Step(7, ["160"],
         "Before acceptance, a shared picture and an otpauth:// link show the Welcome page and save nothing"),
    Step(8, ["68"],
         "I as provider before acceptance: no KeltKey create entry on webauthn.io; the log line; I off again",
         api="37"),
    Step(9, ["69", "75"],
         "The checkbox and its label toggle; Continue only while ticked; tick and page survive a rotation"),
    Step(10, ["122"], "Under ar: RTL pass of the Welcome page, tick and Continue (122, part)"),
    Step(11, ["174", "202"],
         "The setup step with KeltKey off: status line, steps, Open passkey settings; RTL pass (202, part)"),
    Step(12, ["175"], "No way past the setup step: back, reopening, rotation, a fresh start"),
    Step(13, ["1"], "The settings gear under Additional services opens the setup step"),
    Step(14, ["176"], "webauthn.io with KeltKey off: no entry; KeltKey on and back: the notifications step first",
         api="37"),
    Step(15, ["328"], "Not now: the red dot on Settings"),
    Step(16, ["2"], "Register the first passkey on webauthn.io through KeltKey", api="37"),
    Step(17, ["322"], "The probe asks for webauthn.io while notifications are off: nothing is counted (322, part)",
         api="37", depends=("16",)),
    Step(18, ["328"],
         "Turn on notifications: the dialog; after two denials Android's settings; the channel off shows the dot; "
         "allow"),
    Step(19, ["320"], "The probe asks again: the notification for 1 site (320, part)", api="37", depends=("16",)),
    Step(20, ["177"], "A fresh start opens the start view, with KeltKey on and off"),
    Step(21, ["1"], "The settings gear now opens the start view"),
    Step(22, ["188", "189", "190"],
         "KeltKey off after setup: badge and card; a dismissed card stays gone; on again, both go"),
    Step(23, ["202"], "The status row on the Settings tab"),
    Step(24, ["121", "122"],
         "In English, the Info page's Warning section: Confirmed on today's date and the Arabic statement"),
]
