# 5. Every waiver has an end

**Date:** 2026-12-23

## The question

Teams need a way to accept a finding. In many tools that is a list which only grows, and after a year nobody knows why an entry is there.

## The decision

A waiver needs a reason and a date. After that date the finding is back and names the waiver that ended. A mistake in the file stops the build, because a typo could hide too much.

## What it costs

A build can fail on a day when nobody changed anything. That is on purpose, and the message says why. For something that should be off for good, there is `disabledRules`.
