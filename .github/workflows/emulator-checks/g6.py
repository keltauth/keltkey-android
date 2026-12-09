"""G6 — Settings and Info: the steps of emulator-checks design §3, in order.

Setup: Ready.
"""

import setup
from steps import Step

SETUP = setup.READY

STEPS = [
    Step(1, ["178"], "Tabs, the one top bar, (i), state across tab switches and rotation"),
    Step(2, ["179", "195", "205"], "Info tabs, the KeltKey tab's headings, the Settings link in the Codes intro"),
    Step(3, ["180", "329"], "Six sections, collapsible, the provider status and button by status"),
    Step(4, ["225", "409", "212"], "Hardware capabilities shows Software four times, no tap action; Retest"),
    Step(5, [], "RTL pass of Info and Settings"),
]
