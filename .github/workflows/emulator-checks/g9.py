"""G9 — TalkBack (API 37 only): the steps of emulator-checks design §3, in order.

Setup: A screen lock and a fingerprint, I installed, TalkBack on with verbose logging. The group builds its app state
itself with TalkBack on.
"""

from steps import Step

SETUP = {"install": ["I"], "lock": True, "fingerprint": True, "talkback": True}

STEPS = [
    Step(1, ["405"], "The notice's heading is read as a heading (405, part)", feasibility="F1"),
    Step(2, ["76"], "Welcome: (i) Info, the checkbox row with its state, the disabled Continue; accept",
         feasibility="F1"),
    Step(3, ["202", "191", "199"],
         "The status row reads only its text (202, part); Settings, Info tabs, headings, switches",
         feasibility="F1"),
    Step(4, ["127"], "The date line and the statement as one element", feasibility="F1"),
    Step(5, ["212", "205"], "Retest's label; the Settings link announced as a link (both part)", feasibility="F1"),
    Step(6, ["35", "51", "63"], "A passkey row, the chip button, the trash header and its row actions",
         feasibility="F1"),
    Step(7, ["149", "161"], "Code rows, what closes an open row, origins read with the name (161, part)",
         feasibility="F1"),
    Step(8, ["222", "223", "224"], "Focus and reading after the prompt, on a closed row, on the check screen",
         feasibility="F1"),
    Step(9, ["232", "233", "234", "235"],
         "Tones by their Tones: log lines: list, shown code, navigating, none without TalkBack",
         feasibility="F1"),
    Step(10, ["43", "35"],
         "After removing the screen lock: Edit name on a broken passkey; a broken row read as broken (both part)",
         feasibility="F1"),
]
