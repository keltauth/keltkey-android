"""G1 — Gate builds (D, N, R): the steps of emulator-checks design §3, in order.

Setup: None: the freshly booted emulator, no screen lock, none of KeltKey's builds installed.
"""

from steps import Step

SETUP = {}

STEPS = [
    Step(1, ["299"],
         "Install D, N and R without a screen lock: the TEE gate first, back leaves, D's TEE failure lines"),
    Step(2, ["293"], "N and R write no KeltKey line and no library line up to the gate"),
    Step(3, ["410"], "A file of the former bypass file's name: D and N still show the gate, D logs nothing about it"),
    Step(4, ["299"], "With a PIN, D, N and R still show the gate"),
    Step(5, ["new"], "D as passkey provider: webauthn.io offers no KeltKey create entry (from 68, 302)", api="37"),
]
