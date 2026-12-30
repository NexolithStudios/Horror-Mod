# Left the Game

A slow-burn horror mod for NeoForge 1.21.1. Fake players with real names and skins join your world. You get to know them, then one dies, and something starts following you.

It takes about 10 hours (30 in-game days) from the first sign to the ending.

## Done

- [x] Fake players join, leave and die, with real names and skins in Tab
- [x] Fog, light rays and colors that get 20% worse with every dead regular
- [x] Torches and lanterns held in 3D that light up blocks
- [x] The Collector follows you at night
- [x] Fakes you can meet, who play and chat like real people

## To do, in this order

- [ ] New skies
- [ ] Deformed players
- [ ] The Collector's disguise
- [ ] A director that picks who, what and when
- [ ] True form and ending
- [ ] Tapes

## The fakes

- Five regulars keep coming back for days, so you know them before they die. Strangers join once and leave.
- In single player the first one joins late, because anyone joining there is instantly wrong.
- They repeat things you typed days ago. That's only saved in the world folder.
- They use real names and skins but their own UUIDs, so the real person can still join your server.

## The Collector

- He kills the regulars one by one and takes a body part from each. The last part he wants is your head.
- He follows you on some nights. The first two are quiet and the third is certain. After that, every dead regular makes it more likely and brings him closer.
- He's a black shape with a red glow in the fog, and he leaves when you stare or walk up to him.
- Flames lean away from him, and your bed says it isn't safe until he's been. He doesn't go into caves.
- He can't be beaten, and he only kills near the end.

## Deformed players

- Dead regulars come back without the part he took, still wearing their own skin.
- They never join, chat or show up in Tab.

## The disguise

He joins as a dead regular, the one you spent the most time near. The only thing wrong with the skin is that the face is missing.

| Dead regulars | His name        | What he does                          | What he types           |
| ------------- | --------------- | ------------------------------------- | ----------------------- |
| 3             | an obvious typo | doesn't hide the missing face         | that person's old lines |
| 4             | one letter off  | keeps his back to you                 | other people's lines    |
| 5             | perfect         | lets you get close, then turns around | your own lines          |

When you see the face, chat says he left and his name is gone from Tab, but he's still standing there. On a server, only the player he's following can see that the face is missing.

## True form and ending

- He's 5 to 6 blocks tall, lanky and broken, and his skin is mixed from everyone he killed in this world.
- The first two times you meet him he vanishes. The third time he stands up into his true form, and from then on he can kill you.
- If he gets you, he joins as you, and your name is in Tab twice.

## Skies

The sun and moon become round while they're below the horizon. The next day a regular asks in chat if they were always like that.

| What you see        | What it means               |
| ------------------- | --------------------------- |
| A huge moon         | he's following you tonight  |
| A swollen sun       | there's a red moon tonight  |
| A red moon          | someone in Tab dies tonight |
| A face on the moon  | whoever died last           |
| A black sun or moon | today you meet him          |

The clouds get a quality setting and an off switch.

## Tapes

Conversations we record on a phone, for players to find. Each tape is one sound and one small JSON file, in its own `tape/` folder.

## Rules

- Nothing breaks what you built.
- No new world generation, and no voices calling for help.
- The fog and light are Overworld only, and turn off while an Iris shader pack is on.

## Testing

`/ltg join`, `die`, `leave`, `who`, `look <strength> <fog>`, `collector`, `reset`
