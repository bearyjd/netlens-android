---
id: 0102
title: Label earlier results after a failed or unfinished refresh
initiative: wifi-analyzer
project: netlens
owner: maintainer
status: done
accepted_by: bearyjd
accepted_on: 2026-12-27
priority: 2
milestone: m4
depends_on: [0101]
acceptance:
  - If a refresh fails and cached results remain, they keep their original capture time.
  - The screen identifies those results as earlier results in text, not by colour or position alone.
  - A later successful refresh replaces them and shows the new capture time.
---

Accepted by the maintainer on 2026-12-27. Built in #282, released in v1.8.0.
Maps to feature 0092 acceptance a2.

