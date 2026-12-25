I'll check what's left of the old project first, then lay out the new structure.

There is an old project here. I'll see what's in it before touching anything.

Mojang's services aren't reachable from this workspace, so I'll use their docs for the limits. The full 1.21.1 source is here, though, so I can check everything else directly.

Some existing 1.21.1 horror mods come close to parts of this idea. I'll read what they do, so yours doesn't end up repeating them.

The old copies are parked. Before I say your idea is new, I'll check the two mods most likely to overlap with it.

The checks are done and the layout reads well at phone and tablet size. Here's how the pieces fit together:

That's how it runs, and this is the file tree. `leftthegame` is a working name, from the yellow line in chat when a fake dies and leaves.

```text
com/nexolith/leftthegame/
├─ LeftTheGame.java          main class
├─ LeftTheGameClient.java    client setup
├─ ModConfig.java            flashing, volume, pacing
├─ DebugCommand.java         /ltg, force any event
│
├─ memory/                   what it knows
│  ├─ WorldMemory.java       saved: players, fakes, dead
│  ├─ PlayerMemory.java      home, routes, hiding spots
│  ├─ Habits.java            watches you, fills those in
│  └─ Reactions.java         what you did after a scare
│
├─ director/                 when things happen
│  ├─ Director.java          picks who, what, when
│  ├─ Stage.java             unlocks by parts taken
│  └─ Tension.java           builds up, then backs off
│
├─ scare/                    small stuff
│  ├─ Scare.java             base type
│  ├─ Scares.java            the list
│  ├─ SoundScares.java       steps, knocks, breathing
│  └─ HomeScares.java        doors, torches
│
├─ fake/                     who joins
│  ├─ NameMaker.java         random usernames
│  ├─ ProfileFinder.java     name → UUID → skin
│  ├─ ProfilePool.java       keeps a few ready
│  ├─ FakePerson.java        name, skin, personality
│  ├─ FakePeople.java        join, leave, die
│  ├─ TabList.java           vanilla Tab entries
│  └─ FakeChat.java          slow, short replies
│
├─ entity/                   who you see
│  ├─ ModEntities.java
│  ├─ SkinnedEntity.java     base for all three
│  ├─ FakePlayerEntity.java
│  ├─ DeformedEntity.java
│  ├─ CollectorEntity.java   the main one
│  └─ ai/
│     ├─ HumanLook.java      turns like a mouse
│     ├─ HumanMove.java      sprints, jumps, stops
│     ├─ ChoreGoal.java      chops, mines, eats
│     └─ FollowGoal.java     watches, follows, vanishes
│
├─ net/
│  ├─ ModNetwork.java
│  ├─ ScarePayload.java      scares only one player gets
│  └─ ChatLinePayload.java   fake chat, no grey bar
│
├─ sound/ModSounds.java
│
└─ client/
   ├─ ClientScares.java      plays those scares
   ├─ ScreenEffects.java     fog, dark, distortion
   └─ render/
      ├─ SkinnedRenderer.java    vanilla player model
      ├─ DeformedRenderer.java
      ├─ CollectorRenderer.java
      ├─ Deformation.java        stretch, bend, remove
      └─ SkinPatcher.java        joins stolen parts

resources/
├─ META-INF/accesstransformer.cfg
├─ assets/leftthegame/
│  ├─ lang/  sounds/  sounds.json
│  ├─ deformations/*.json    tweak, F3+T, look again
│  └─ shaders/post/*.json    screen effects
└─ data/leftthegame/fakes/
   ├─ names.json             word lists for usernames
   └─ chat.json              what fakes say
```

Each player gets their own memory, and it's used against them: it waits on your route home, checks your usual hiding spots first, and repeats scares that worked.

**Build the fakes first**

I read up on five similar mods. Tracking your routes and habits is already Understudy's thing, and fake join messages and a double of you are already in The Last One Here. None of the five pages mention people with real skins who live in your world for days, die, and come back deformed. That part is yours.

**Add**

- **The Collector:** this is the main entity. It starts blank, and each fake it kills gives it one body part, still wearing that person's skin. The fake comes back deformed around what's missing. Five fakes give it a torso, arms and legs, and the last part it needs is your head.
- **Regulars:** the same few people keep joining for days, so you know them before they die. In single player the first should come late, since anyone joining is instantly wrong.
- **Chat memory:** a fake repeats something you typed days ago. It's only saved in the world folder.

**Cut from ChatGPT's plan**

- **GeckoLib:** every entity uses the player model, so there's nothing to make in Blockbench.
- **Shader support:** 1.21.1 can already warp and tint the screen, and anyone who wants shader packs can run Iris.
- **World generation:** it has nothing to do with being followed and learned.
- **Voices calling for help:** chat does this without recordings.

**Tweaks to your fakes**

- **Names:** these come from word lists plus numbers. Eight random letters is 209 billion possible names, so almost none would exist.
- **Lookups:** we can only ask Mojang about 200 times every two minutes, so a few people get fetched early and saved. I couldn't reach Mojang from here, so the hit rate is untested.
- **UUID:** a fake uses the real name and skin but its own UUID, so the real person can still join your server.
- **Tab:** this is the vanilla list. In single player it starts working by itself once a second name is on it.

**Questions** (say "go" to take all my picks)

1. Is Left the Game a good name? I moved off Something Is Wrong because QuickWhispers, another NeoForge 1.21.1 horror mod, has almost the same line as its tagline.
2. Does the Collector work as the main entity, or do you have your own look in mind?
3. How dangerous is it? My pick: it only kills you near the end, you can't beat it, and nothing breaks your builds. If it gets you, it joins as you, and your name is in Tab twice.
4. How slow is the burn? My pick: about 10 hours of play (30 in-game days) from first sign to ending.

Once you answer, I'll send the setup block and the first files to type. Want me to put this on a Whiteboard?

I moved the old project aside instead of deleting it, because there were four copies and none were ever pushed to GitHub.

Want me to permanently delete all four old Something Is Wrong folders? That can't be undone.
