"""G4 — App checks (probe): the steps of emulator-checks design §3, in order.

Setup: Ready, and on API 37 passkeys for four sites. M7 names only webauthn.io; the other three sites are not chosen
yet, so the setup has the passkey of ready.
"""

import setup
from steps import Step

SETUP = setup.READY

STEPS = [
    Step(1, ["319"], "The silent probe gets false for a held and for an unheld rpId, with no sheet"),
    Step(2, ["320"],
         "N sites, an alert per request, repeats, the warning icon, a second probe copy, a silenced channel",
         api="37"),
    Step(3, ["334"], "The hint at 2-3 sites, the severe warning from 4; a burst leaves the final N", api="37"),
    Step(4, ["321"],
         "Check: the dialog and Download per site; offline the sites stay pending; a forged APP_CHECK intent",
         api="37"),
    Step(5, ["322"], "A swiped notification returns; back and outside tap change nothing; Reject starts again at 1",
         api="37"),
    Step(6, ["335"], "A site that arrives while the dialog is open stays pending", api="37"),
    Step(7, ["401"], "The probe with an origin: no result, one notification per request", api="37"),
    Step(8, ["402"], "A create request from such a browser is refused before any prompt"),
    Step(9, ["324"],
         "Create in the probe: the prompt title, the download, the refusal, the key deleted, an excluded passkey"),
    Step(10, ["326"], "An unreachable site refuses; Cancel during the download signs nothing and deletes the key"),
    Step(11, ["325"], "Trial: the occupier holds the slots; a pruned operation prompts again without a second download",
         api="37", feasibility="F6"),
]
