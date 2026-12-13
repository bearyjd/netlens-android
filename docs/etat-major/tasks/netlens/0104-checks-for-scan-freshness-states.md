---
id: 0104
title: Add checks for fresh, failed-with-cached and no-data scan states
initiative: wifi-analyzer
project: netlens
owner: maintainer
status: draft
priority: 3
milestone: m4
depends_on: [0101, 0102, 0103]
acceptance:
  - A check covers fresh results with a capture time.
  - A check covers a failed refresh that keeps earlier results and their original capture time.
  - A check covers the absence of scan data.
---

Draft for maintainer review. This is the proof for milestone m4 checkpoint c1 (a passing check).

