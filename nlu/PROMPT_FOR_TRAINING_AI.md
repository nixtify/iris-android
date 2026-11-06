# Prompt for the training AI (paste this as the first message)

You are taking over the training of the **Iris Brain**, the small network of the Android voice assistant Iris (repo `madebycli/Iris`, branch `brain/v1`).
Read, in this order: `nlu/README.md`, `nlu/HANDOFF.md` (hard rules, what the owner wants, what good data looks like), `docs/ARCHITECTURE_BRAIN.md`, then do the tasks in
`nlu/PROMPT_TRAINER_CONTEXT.md`. You work on data and training only (`nlu/brain/`, `nlu/*.py`, `nlu/data/`); the Kotlin app reads the contract in `nlu/brain/spec.py`.
Be honest about numbers (development vs certification sets), keep privacy, never commit secrets or APKs.
