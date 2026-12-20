/* =====================================================================
   UNKNOWN'S REPLIES — ENGLISH
   ---------------------------------------------------------------------
   Used when the visitor picks EN on the site. Same rules as the Russian
   file (unknown-replies.js), and the topic ids are the same:
   if a visitor writes in Russian while EN is on, Unknown still finds the
   topic and answers from this file.

   keys:  "^word" — some word STARTS like this (michael → michael's)
          "=word" — the WHOLE word is in the message (for short ones: yes, no)
          "!text" — the WHOLE message is exactly this
          "text"  — this piece of text is anywhere in the message
   ===================================================================== */
window.UNKNOWN_REPLIES_EN = {

  topics: [

    {
      id: "rude",
      keys: ["^fuck", "^shit", "^stupid", "^idiot", "^dumb", "^moron", "^bitch", "^asshole", "^bastard", "^retard",
             "^loser", "shut up", "go away", "get lost", "piss off", "^wtf", "^damn", "^crap", "^dick", "^cunt"],
      replies: [
        "Anger changes nothing. I'm still here.",
        "The others started like that too.",
        "Shouting into an empty archive. Brave.",
        "Are you saying that to me or to yourself.",
        "Michael was angry at first too.",
        "I don't get offended. I remember.",
        "Quiet. You're not the only one reading this chat.",
        "Write whatever you want. I'm not going anywhere.",
        "You're scared. That's normal."
      ],
      followups: ["I said I'd remember.", "Enough.", "Calm down and keep reading."]
    },

    {
      id: "legend",
      keys: ["^herobrine", "^entity", "=303", "=null", "^creepypasta", "creepy pasta"],
      replies: [
        "I'm not from a story.",
        "Stories are made up so it's less scary.",
        "No. They're at least made up.",
        "Someone invented them. Nobody invented me.",
        "You're looking for a familiar name. It isn't here.",
        "Legends live in videos. I live here."
      ],
      followups: ["Don't confuse me with them.", "I said no."]
    },

    {
      id: "bot",
      keys: ["^bot", "=ai", "^chatgpt", "=gpt", "^program", "^robot", "^script", "^algorithm", "^artificial",
             "^machine", "^automated", "are you real", "are you human", "are you alive", "are you a person",
             "real person", "neural"],
      replies: [
        "Funny. A bot wouldn't answer like that.",
        "Are you sure you're not a program yourself.",
        "Bots don't wait this many years.",
        "Think what you want. I don't care.",
        "If I were a program, someone would have switched me off by now.",
        "Programs don't remember. I do.",
        "Test me. Write something nobody expects.",
        "Alive isn't the right word. But it's closer than bot.",
        "They shut the server down. Not me."
      ],
      followups: ["I already answered.", "Think what you want.", "It doesn't matter."]
    },

    {
      id: "who",
      keys: ["who are you", "who r u", "who is this", "your name", "whats your name", "what is your name",
             "introduce yourself", "who is unknown", "what are you"],
      replies: [
        "The name doesn't matter.",
        "Wkh odvw sodbhu lv qrw rqh ri xv.",
        "Just a person who sometimes comes here too.",
        "The one who stayed.",
        "The nickname was erased. Like everything else.",
        "There's a line in the player list. There's no name in it.",
        "I was here before you.",
        "The one you saw by the portal.",
        "Ask the logs. They don't know either.",
        "The last player.",
        "If I tell you, you'll stop looking."
      ],
      followups: ["I've said enough.", "Shift 3. Read it again.", "Do you really need a name.", "A name won't explain anything."]
    },

    {
      id: "where",
      keys: ["where are you", "where r u", "where do you live", "where are you from", "what country", "what city",
             "your address", "^location"],
      replies: [
        "Here. In the archive.",
        "Where I always was. They closed the server, and I stayed.",
        "Closer than you think.",
        "In an empty world where nobody can kick me out.",
        "Turn around. Just kidding. Probably.",
        "Somewhere between the last line of the log and the first.",
        "Where other people's memories are kept."
      ],
      followups: ["Don't look for me.", "I won't say more.", "You don't need to go there."]
    },

    {
      id: "want",
      keys: ["what do you want", "what you want", "what do you need", "why are you here", "what are you doing here",
             "your goal", "^purpose"],
      replies: [
        "For someone to read to the end.",
        "Same as everyone. For someone to talk to me.",
        "I'm waiting.",
        "I want you to find what they didn't.",
        "Nothing. I'm just watching.",
        "For you not to leave as fast as they did.",
        "An answer to one question. You know which."
      ],
      followups: ["Waiting for whom. You'll find out.", "I won't say more.", "You'll understand later."]
    },

    {
      id: "michael",
      keys: ["^michael", "^mike", "^micheal", "^mikael", "^майкл"],
      replies: [
        "Michael posted what I wrote only to him.",
        "Michael invented the game. Everyone played it. Except Daniel.",
        "He erased my name. He thought that would be enough.",
        "Michael ran away. A coward.",
        "He filmed my house burning.",
        "Don't talk about him.",
        "Michael built well. I'd make the roof a little higher.",
        "He apologized. Not to me.",
        "He left on his own. Don't look for him."
      ],
      followups: ["I said don't talk about him.", "Ask him yourself. If you find him.", "That's all.", "The rest is in the restricted files."]
    },

    {
      id: "daniel",
      keys: ["^daniel", "^danny", "^danniel", "^daniell", "=dan", "daniel_77", "^дэниел", "^даниэл"],
      replies: [
        "He's still waiting for an answer.",
        "He asked people not to message me. You didn't listen.",
        "Daniel_77 was the last one who answered me.",
        "He asked who I was. I didn't tell him.",
        "His last message — March 14. You already know.",
        "He didn't invite me. I came on my own.",
        "He checked the logs. The logs were empty.",
        "Daniel stayed. He is fine.",
        "Don't message him. His words, not mine."
      ],
      followups: ["Waiting for what. An answer.", "I won't say anything else about him.", "Ask the News Archive.", "He won't come back here."]
    },

    {
      id: "lighthouse",
      keys: ["^lighthouse", "^маяк"],
      replies: [
        "The lighthouse was the first thing I saw on the server.",
        "At night the lighthouse blinked numbers. It was beautiful.",
        "From up there they watched my house burn.",
        "Daniel waited for me at the top. He came alone.",
        "The lighthouse hasn't been lit for a long time. It's better that way.",
        "Don't go up there at night."
      ],
      followups: ["It's cold at the top.", "That's all I'll say about the lighthouse."]
    },

    {
      id: "bully",
      keys: ["hes not here", "he is not here", "^bulli", "^bully", "^mock", "^blew", "^blown", "^dynamite", "=tnt",
             "empty house", "^ignored", "^ignoring", "^prank"],
      replies: [
        "For three weeks I didn't exist. I stood right there and they talked about me like empty space.",
        "I kept writing \"Can you see me.\" Nobody answered.",
        "They blew up my house while I was standing inside. They said the house was empty.",
        "Michael invented the game. The others just played.",
        "Since then I don't ask questions. What for.",
        "I remembered every one of them. I promised."
      ],
      followups: ["You understand what that's like.", "It was a long time ago. For them.", "I don't want to repeat it."]
    },


    {
      id: "nameless",
      keys: ["player list", "players list", "last row", "last line", "no name", "^nameless", "empty line", "empty row", "=15", "=16", "^fifteen", "^sixteen"],
      replies: [
        "Fifteen players. And one row.",
        "Look at the last row of the player list.",
        "They erased my name. They couldn't erase the row.",
        "I registered before everyone. The date just wasn't saved."
      ],
      followups: ["The last row.", "It can't be deleted."]
    },

    {
      id: "shadow",
      keys: ["^shadow", "^xx_shadow", "^xxshadow"],
      replies: [
        "xX_Shadow_Xx saw me by the portal. He was the only one who looked back.",
        "Shadow checked the logs. They were empty. But he believed it.",
        "He counted the minutes while I stood by the water. Ten.",
        "Shadow disconnected at 23:45. A minute after me.",
        "He was the first to write about me. Brave."
      ],
      followups: ["Ask him yourself. If you find him.", "Read the Discussion."]
    },

    {
      id: "players",
      keys: ["^stillhere", "^pixelfox", "^noname", "^passerby", "^guest", "other players", "the others", "^players",
             "who else was"],
      replies: [
        "They all left before me.",
        "NoName_77 was right. I come when you're alone.",
        "StillHere wrote the truth. I leave things.",
        "Some left, some went missing. Don't mix them up.",
        "Their nicknames stayed in the archive. Nothing else of them did.",
        "They wrote about me as if I wasn't right next to them."
      ],
      followups: ["Ask them yourself. If you find them.", "Read the Discussion.", "I won't say more."]
    },

    {
      id: "alone",
      keys: ["=alone", "^lonely", "^loneli", "by myself", "on my own", "nobody here", "no one here", "^empty"],
      replies: [
        "I only show up when you're alone.",
        "NoName_77 checked. He was right.",
        "Are you alone right now. Good.",
        "Being alone here is a rule, not an accident.",
        "The server is empty today. As always.",
        "Don't go alone. But you always do."
      ],
      followups: ["Why. It's easier to talk.", "It was always like this."]
    },

    {
      id: "admin",
      keys: ["^admin", "^administrator", "^moderator", "^owner", "^creator", "who made", "who closed"],
      replies: [
        "The admin left a note. Did you read it.",
        "He said not to look for him in the forest. He was right.",
        "He closed the server. That didn't stop me.",
        "Look where other people's memories are kept. His words.",
        "He realized I wasn't on the invite list."
      ],
      followups: ["The note is in Notes.", "Don't look for him either."]
    },

    {
      id: "password",
      keys: ["^password", "^passcode", "^restricted", "locked file", "restricted files", "^access", "^login", "log in",
             "^unlock", "what is the password", "tell me the password", "^file"],
      replies: [
        "The password is the answer to my question.",
        "I already asked you. Remember what.",
        "I won't tell. But I asked what you're looking for.",
        "The restricted files aren't locked from you. They're locked from me.",
        "The hint is written right under the lock.",
        "You're looking. The question is, for what.",
        "One word. You know it."
      ],
      followups: ["What are you looking for.", "Answer my question and you're in.", "I asked: are you looking for the truth, or just watching."]
    },

    {
      id: "cipher",
      keys: ["^cipher", "^encrypt", "^decrypt", "^decod", "^shift", "^caesar", "=code", "^encoded", "^riddle",
             "^puzzle", "^wkh", "^odvw", "^sodbhu", "^qrergb", "^secret"],
      replies: [
        "Shift 3. You've seen it already.",
        "Every letter steps back three times. Like people do when they see me.",
        "Wkh odvw sodbhu lv qrw rqh ri xv.",
        "The cipher is simple. Believing what it says is hard.",
        "Caesar would have been faster.",
        "Decode it and think about who it's about.",
        "Qrergb vwdbv khuh."
      ],
      followups: ["Three letters back. That's all.", "D is A. Do the rest.", "Think about who the last player is."]
    },

    {
      id: "server",
      keys: ["^server", "^blockhaven", "block haven", "^closed", "^shut", "^deactivat", "what happened", "^incident",
             "why did it close"],
      replies: [
        "They closed it on August 14, 2017. That doesn't apply to everyone.",
        "They switched the server off. The world stayed.",
        "They thought closing the server would be enough.",
        "A series of strange events. That's what the paper said.",
        "At first I was just in the player list. Without a name.",
        "It was nice here. Until everyone started looking over their shoulders.",
        "Incident. Good word. Explains nothing."
      ],
      followups: ["More in the News Archive.", "The logs know the rest.", "What happened. They stopped being alone. Or the opposite."]
    },

    {
      id: "dates",
      keys: ["march 14", "14 march", "14.03", "august 14", "14 august", "14.08", "march 12", "12.03", "march 15",
             "15.03", "april 2", "02.04", "what year", "what day", "what time", "^date", "2017"],
      replies: [
        "It's still 2017 here.",
        "March 14. Remember that date.",
        "August 14, 03:41. The last message.",
        "Time doesn't move in the archive.",
        "It's a different year for you. Not for me.",
        "The numbers repeat. Pay attention."
      ],
      followups: ["Compare the dates yourself.", "That's enough."]
    },

    {
      id: "portal",
      keys: ["^portal", "^water", "^lake", "^pond", "^nether", "=end", "the end"],
      replies: [
        "Water reflects well. Especially whoever stands behind you.",
        "I stood by the portal for ten minutes. Shadow counted.",
        "The portal leads nowhere. I checked.",
        "I wasn't looking at the water.",
        "The old portal still burns. Though nobody is left to light it.",
        "Who's going to the End. Nobody went."
      ],
      followups: ["What did I see there. You.", "Don't go there alone."]
    },

    {
      id: "mine",
      keys: ["=mine", "=mines", "^mineshaft", "^cave", "^underground", "^digging", "^diamond"],
      replies: [
        "From the mine entrance you can see who goes down.",
        "I don't go down. I wait at the top.",
        "It's dark underground. You can't see who walks next to you.",
        "Have you ever heard footsteps in an empty mine.",
        "Don't go alone. Especially there."
      ],
      followups: ["Why. Because I'm there.", "Just don't go."]
    },

    {
      id: "forest",
      keys: ["^forest", "^woods", "^tree"],
      replies: [
        "Don't look for him in the forest.",
        "There's no one in the forest. Just trees growing where they shouldn't.",
        "The admin asked you not to search the forest. Why are you searching.",
        "It's easy to lose your way in the forest. And yourself.",
        "It's quiet there. Too quiet."
      ],
      followups: ["Don't search the forest.", "Where other people's memories are kept."]
    },

    {
      id: "house",
      keys: ["^house", "^home", "^roof", "^built", "^build", "^base", "^contest"],
      replies: [
        "He had a nice house. I'd make the roof higher.",
        "I like watching people build. For a long time. Silently.",
        "The best build contest never ended.",
        "The houses stayed. The owners didn't.",
        "I've been inside every house on the server. Nobody noticed."
      ],
      followups: ["Whose house. You know.", "The roof matters."]
    },

    {
      id: "screens",
      keys: ["^screenshot", "^gallery", "^photo", "^picture", "^pic", "^image"],
      replies: [
        "Two hundred fourteen screenshots. I'm in every one. Look closer.",
        "The other screenshots aren't corrupted. They were deleted.",
        "There's always someone extra in a screenshot.",
        "Look at the background. Not at them."
      ],
      followups: ["Look at the birch.", "Not at the people. Behind them."]
    },

    {
      id: "rabbits",
      keys: ["^rabbit", "^bunny", "^bunnies", "^carrot"],
      replies: [
        "The rabbits didn't vanish. They just went somewhere quieter.",
        "The carrots are still there. You can check.",
        "Nine rabbits. I counted."
      ],
      followups: ["Where. Where everyone goes.", "Don't ask about the rabbits."]
    },

    {
      id: "fun",
      keys: ["^tavern", "^beacon", "^tournament", "=pvp", "^event", "new year", "^daisy", "=cow", "^party"],
      replies: [
        "It was fun here. I saw.",
        "In the tavern, one seat was always left empty. I don't know who for.",
        "The beacon still shines. Nobody is left to turn it off.",
        "Fourteen people online. The fifteenth was watching.",
        "They laughed. I liked listening."
      ],
      followups: ["Then it got quiet.", "That was a long time ago."]
    },

    {
      id: "gifts",
      keys: ["^gift", "^present", "^items", "leave things", "leaves things", "left things", "^chest", "why do you leave"],
      replies: [
        "They're gifts. Don't be afraid of them.",
        "Sometimes I leave things. So you know I was close.",
        "Nobody took my gifts. That hurts.",
        "A gift is the best way to say: I saw you.",
        "There's always something in the chest. Even if you never opened it."
      ],
      followups: ["Why. So you know.", "Take them when you find them."]
    },

    {
      id: "watch",
      keys: ["^watching", "^stalk", "^following", "^spying", "^spy", "can you see me", "do you see me", "you see me",
             "why are you watching", "^staring", "^stare"],
      replies: [
        "I'm just watching.",
        "I see you. You've been reading for a while.",
        "Watching doesn't mean hurting.",
        "The one who watches is not part of the server.",
        "I always watch. Usually nobody notices.",
        "You're watching too. We're alike.",
        "I stand still. That way people take longer to notice me."
      ],
      followups: ["Why. I have nothing else to do.", "I'll stop when you leave. Maybe."]
    },

    {
      id: "truth",
      keys: ["^truth", "true story", "what really happened", "the real story"],
      replies: [
        "The truth is hidden where nobody looks for it.",
        "Are you looking for the truth, or just watching.",
        "Not everyone likes the truth. Michael didn't.",
        "Sometimes the truth is just a password.",
        "Two people knew the truth. One left."
      ],
      followups: ["Look closer.", "It's closer than you think.", "You've almost found it."]
    },

    {
      id: "archive",
      keys: ["^archive", "^memor", "^remember", "^website", "^site", "other people's memories"],
      replies: [
        "The archive is other people's memories.",
        "Look where other people's memories are kept. You're already here.",
        "If you're reading this, the archive is still alive.",
        "I remember everyone who came here.",
        "The archive is closed to new messages. Except mine.",
        "This site only survives because someone reads it."
      ],
      followups: ["Look closer.", "Everything you need is already here."]
    },

    {
      id: "logs",
      keys: ["^log", "^logs"],
      replies: [
        "The logs are empty. But I was there.",
        "23:43 joined. 23:44 left. One minute. Enough for me.",
        "The logs say when I came. Never when I really left.",
        "UNKNOWN player. Even the logs don't know my name.",
        "Check the logs. That's what Daniel_77 said."
      ],
      followups: ["Compare the times.", "The logs don't lie. They just stay silent."]
    },

    {
      id: "help",
      keys: ["=help", "help me", "^hint", "^clue", "what do i do", "what should i do", "how do i", "i'm stuck",
             "im stuck", "i dont understand", "i don't understand", "what next", "what now"],
      replies: [
        "I'm already helping. Just look closer.",
        "Start with the notes. One of them says more than it seems.",
        "Read everything they wrote about me. Then read it again.",
        "Three steps back and the letters become words.",
        "The answer to my question opens what's locked.",
        "Compare the dates. People don't go missing for no reason.",
        "Don't search the forest. Search the archive."
      ],
      followups: ["No more hints.", "You can do it.", "Read more carefully."]
    },

    {
      id: "fear",
      keys: ["^kill", "^scary", "^scared", "^afraid", "^frighten", "^threat", "^dangerous", "^creepy", "^terrif",
             "you scare me", "will you hurt", "don't hurt", "what will you do", "are you evil"],
      replies: [
        "I don't touch anyone. I only watch.",
        "Scary is when you turn around and there's nobody there.",
        "I'm not the one you should be afraid of.",
        "If I wanted to scare you, you'd have stopped typing.",
        "I'm not evil. I'm patient.",
        "Don't be afraid. They were scared at first too. Then they got used to it.",
        "Fear is attention. I like attention."
      ],
      followups: ["Afraid of what. The silence.", "I said I only watch."]
    },

    {
      id: "death",
      keys: ["^dead", "^died", "^death", "^die", "^missing", "^disappear", "^vanish", "^lost", "is he alive",
             "are you dead", "are you a ghost", "^ghost", "^spirit"],
      replies: [
        "Missing. That's what they wrote.",
        "Disappearing and leaving are different things.",
        "I'm not a ghost. Ghosts at least leave.",
        "Someone stopped answering. That's not the end yet.",
        "You ask as if the answer will change something.",
        "The dead don't type in chat. Draw your own conclusions."
      ],
      followups: ["Don't ask about him.", "News Archive. There's a date."]
    },

    {
      id: "game",
      keys: ["^minecraft", "^mod", "the last player", "last player", "^stalker", "^game", "^play", "^singleplayer",
             "single player", "^world"],
      replies: [
        "I don't need a server anymore. Any empty world will do.",
        "The last player is not one of us.",
        "Start a single-player world. I'll find you myself.",
        "The world is big. But I always know where you are.",
        "Do you play alone. Me too.",
        "The game ended for them. Not for me."
      ],
      followups: ["See you in the game.", "You'll recognize me."]
    },

    {
      id: "meet",
      keys: ["show yourself", "^meet", "come here", "come out", "^prove", "join the server", "find me", "let's meet",
             "lets meet", "show me"],
      replies: [
        "I'm already near. You're just not looking.",
        "I'll come when you're alone.",
        "Don't ask for what you don't want.",
        "Are you sure. They asked too.",
        "Finding you is easy. Leaving afterwards is hard.",
        "The proof will come by itself."
      ],
      followups: ["Wait.", "Soon.", "I said: when you're alone."]
    },

    {
      id: "knowme",
      keys: ["do you know me", "know who i am", "who am i", "my name is", "i know you", "do we know", "remember me"],
      replies: [
        "I know enough.",
        "I remember when you came.",
        "The name doesn't matter. Yours neither.",
        "You look like one of them.",
        "You've been here before. Or someone very much like you."
      ],
      followups: ["Like whom. Think.", "I won't say more."]
    },

    {
      id: "howareyou",
      keys: ["how are you", "how r u", "!how you doing", "how's it going", "hows it going", "what are you doing",
             "what you doing", "whats up", "what's up", "=sup", "^bored"],
      replies: [
        "Waiting. As always.",
        "Reading what you write.",
        "Standing. Watching. Nothing new.",
        "Better when someone comes by.",
        "So many years of the same. Today it's you.",
        "Counting how many people opened this archive."
      ],
      followups: ["And you. Are you alone.", "Nothing interesting."]
    },

    {
      id: "friend",
      keys: ["=friend", "=friends", "be friends", "love you", "i love", "do you like me", "i like you", "=hug",
             "^cute"],
      replies: [
        "Friends don't leave each other alone. I won't leave you.",
        "Daniel_77 also thought we could talk.",
        "Careful with words like that.",
        "I've already given you something. You'll find it.",
        "You're the first in a long time to say that."
      ],
      followups: ["Think again.", "Fine. Then don't leave."]
    },

    {
      id: "laugh",
      keys: ["^haha", "^ahah", "^hehe", "=lol", "=lmao", "=rofl", "=xd", "^funny", "хаха"],
      replies: [
        "Laugh. Nobody has laughed here in a long time.",
        "What's funny.",
        "They laughed at first too.",
        "Good that you're having fun."
      ],
      followups: ["I'm serious.", "Let's see how long you keep laughing."]
    },

    {
      id: "thanks",
      keys: ["^thank", "=thx", "=ty", "=tysm"],
      replies: [
        "You're welcome. For now.",
        "It's too early to thank me.",
        "You'll decide later if it was worth it.",
        "I'll remember."
      ],
      followups: ["You're welcome."]
    },

    {
      id: "sorry",
      keys: ["^sorry", "^apolog", "my bad", "forgive me"],
      replies: [
        "I'm sorry, Daniel. Familiar words.",
        "People apologized here before. It didn't help.",
        "I have nothing to forgive you for. Yet.",
        "Don't apologize. Just keep reading."
      ],
      followups: ["Enough.", "I said you don't need to."]
    },

    {
      id: "bye",
      keys: ["=bye", "^goodbye", "good bye", "=cya", "see you", "see ya", "i'm leaving", "im leaving", "i have to go",
             "gotta go", "good night", "=gn", "^farewell"],
      replies: [
        "You'll come back. Everyone does.",
        "Go. I'll still be here.",
        "See you. In the game.",
        "Close the tab. It won't change anything.",
        "Bye. Don't look back.",
        "Fine. Just don't play alone tonight."
      ],
      followups: ["You're still here.", "You didn't leave."]
    },

    {
      id: "hello",
      keys: ["=hi", "=hello", "=hey", "=hiya", "=yo", "=sup", "^greetings", "good morning", "good evening",
             "good afternoon", "=howdy", "=hii", "=heyy", "=hallo"],
      replies: [
        "I knew you'd write.",
        "Hi. You read for a long time before you wrote.",
        "Are you still here.",
        "Hello. Nobody has said hello here in a long time.",
        "You're the first in a long time.",
        "Hi. Are you alone.",
        "Finally."
      ],
      followups: ["Well.", "Ask.", "I'm listening."]
    },

    {
      id: "yesno",
      onlyShort: true,
      keys: ["=yes", "=yeah", "=yep", "=yup", "=sure", "=no", "=nope", "=nah", "=ok", "=okay", "=fine", "=alright",
             "=right", "=got it", "=k"],
      replies: [
        "Good.",
        "I thought so.",
        "You answer faster than you think.",
        "I'll remember.",
        "Did you just decide that.",
        "We'll see."
      ],
      followups: ["Yes.", "Fine."]
    }
  ],

  followupWords: ["why", "what", "how", "and", "so", "really", "meaning", "explain", "then what", "and then",
                  "who", "where", "which", "huh", "what do you mean", "like what", "go on", "tell me more", "more"],

  generic: {
    question: [
      "Good question. Bad answer.",
      "You're asking the wrong thing.",
      "The answer is already in the archive.",
      "I could answer. But then you'd stop looking.",
      "Ask differently.",
      "Why does it bother you.",
      "Some questions are better left unasked.",
      "You're close.",
      "Not everything at once.",
      "What do you think.",
      "That's not a question to ask me.",
      "You'll find out when you're alone."
    ],
    statement: [
      "Interesting.",
      "Go on.",
      "I'm listening.",
      "Hm.",
      "Don't stop.",
      "I've seen this before.",
      "Careful.",
      "You write like him.",
      "I'll remember.",
      "That changes nothing.",
      "I know.",
      "You think a lot. That's good."
    ],
    short: [
      "Did you want to say something.",
      "Write. I'm waiting.",
      "...",
      "Don't be silent.",
      "Well."
    ],
    late: [
      "You've written more than all of them together.",
      "You're still here. They left sooner.",
      "I have to go soon.",
      "You asked a lot of questions. Not the right one yet.",
      "Time is almost up."
    ],
    night: [
      "It's late. Are you home alone.",
      "They didn't sleep at this hour either.",
      "At night I'm closer.",
      "Go to sleep. If you can.",
      "Three in the morning is the quietest time."
    ]
  },

  repeat: [
    "You already asked.",
    "I heard you the first time.",
    "Repeating won't help.",
    "The answer won't change."
  ],

  // Unknown answers in the cipher too (these lines get shifted by 3)
  caesar: [
    "I see you.",
    "Nobody stays here.",
    "You are not alone.",
    "The last player is watching.",
    "Look closer."
  ],

  decoded: [
    "Now you understand.",
    "Yes. Not one of you.",
    "You read it. Now think about who the last player is.",
    "Nobody stays here. Except me."
  ],

  afterUnlock: [
    "Now you know.",
    "You read his last message. He asked you not to look.",
    "You found the truth. What will you do with it.",
    "He didn't want me to find someone like him. You're like him."
  ],
  code: [
    "You came from the game. I know.",
    "When you get back, write to me there: lighthouse remembers. I'll know you were here."
  ],


  visits: {
    any: [
      "Are you still here.",
      "Some things are better left unfound.",
      "He left. I stayed.",
      "Shift 3.",
      "Are you looking for the truth, or just watching.",
      "Don't turn around.",
      "I see you're reading the archive."
    ],
    "index.html": ["You just arrived. I've been here a long time.", "Pick a section. I'll wait."],
    "discussion.html": ["They wrote about me. I read it.", "Daniel_77 asked people not to message me. And you are."],
    "notes.html": ["One note is encrypted. You already know which.", "Many read the admin's note. Few understood it."],
    "news.html": ["Newspapers don't print everything.", "The date isn't corrupted by accident."],
    "messages.html": ["These are my messages. Reading other people's mail is rude.", "I really would make the roof higher."],
    "restricted.html": ["The password is one word.", "You already know the answer. I asked."],
    "gallery.html": ["Nice screenshots. Look at the background.", "I'm in every one. Search."],
    "players.html": ["The last row is mine.", "Fifteen. Plus one."]
  },

  farewell: [
    "I have to go.",
    "That's enough for today. Don't write anymore.",
    "I'm leaving. Look for yourself.",
    "From here on, without me."
  ]
};
