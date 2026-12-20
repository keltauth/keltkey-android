# Requirements: the build-apk run by its number, or the newest one

Related: [design](design.md) · [tasks](tasks.md) · [manual checks](device-test.md)

The start form of `emulator-checks` asks for a `build-apk` run id, which GitHub's pages do not show. After this
change it asks for the run number (`#164`), and an empty field means the newest suitable run.

1. `BUILD_RUN` SHALL accept a `build-apk` run number, with or without `#`, or nothing.
2. Empty SHALL select the newest successful manual `build-apk` run on the branch the suite runs on that still has the
   five artifacts the suite needs; without one, the start SHALL be refused with a message naming the branch.
3. A number that does not name such a run SHALL be refused with a message naming the number.
4. The report SHALL name the run used (number, branch, commit) and SHALL warn when `app/` or the build files differ
   between that run's commit and the suite's commit.
