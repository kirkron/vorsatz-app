"""The website's "how it works" pages, EN and DE (D-98, D-100). Run from the repo root: python tools/site/make-explainers.py .

Each page leads with the planning strategy people search for (title, H1, a general part with the research), then
"How Vorsatz does it" with the app's actual rules. Slim brand bar on top, the download at the end (no hero).
"""
import os, re, sys
os.chdir(sys.argv[1] if len(sys.argv) > 1 else '.')
SITE = 'https://kirkron.github.io/vorsatz-app/'
CSSV = re.search(r'site\.css\?v=(\d+)', open('docs/index.html', encoding='utf-8').read()).group(1)
V = '<i>Vorsatz</i>'

TOPICS = ['suggestions', 'lookahead', 'estimates', 'recurring', 'evening', 'resolutions', 'mentalload']
SLUG = {
    'en': {'suggestions': 'how-it-works/suggestions/', 'lookahead': 'how-it-works/look-ahead/', 'estimates': 'how-it-works/time-estimates/',
           'recurring': 'how-it-works/recurring-tasks/', 'evening': 'how-it-works/evening-reminder/',
           'resolutions': 'how-it-works/keeping-resolutions/', 'mentalload': 'how-it-works/mental-load/'},
    'de': {'suggestions': 'de/so-funktionierts/vorschlaege/', 'lookahead': 'de/so-funktionierts/vorausschauen/', 'estimates': 'de/so-funktionierts/zeitschaetzungen/',
           'recurring': 'de/so-funktionierts/wiederkehrende-aufgaben/', 'evening': 'de/so-funktionierts/abenderinnerung/',
           'resolutions': 'de/so-funktionierts/gute-vorsaetze/', 'mentalload': 'de/so-funktionierts/mental-load/'},
}
NAV = {
    'en': {'suggestions': 'Plan your day from your to-do list', 'lookahead': 'See what’s coming: a look-ahead against time blindness',
           'estimates': 'Why everything takes longer than planned', 'recurring': 'Recurring tasks you keep putting off',
           'evening': 'Plan tomorrow tonight', 'resolutions': 'Keeping your resolutions: why good intentions fail, and what helps',
           'mentalload': 'Mental load: planning ahead so others don’t have to think for you'},
    'de': {'suggestions': 'Den Tag aus der To-do-Liste planen', 'lookahead': 'Sehen, was kommt: Vorausschauen gegen Zeitblindheit',
           'estimates': 'Warum alles länger dauert als geplant', 'recurring': 'Wiederkehrende Aufgaben, die liegen bleiben',
           'evening': 'Morgen schon heute Abend planen', 'resolutions': 'Gute Vorsätze umsetzen: warum sie scheitern und was hilft',
           'mentalload': 'Mental Load: vorausplanen, damit andere nicht für dich mitdenken müssen'},
}

P = {}

# ------------------------------------------------------------------ suggestions
P[('en', 'suggestions')] = dict(
 title='Time blocking: how to plan your day from your to-do list',
 h1='Plan your day from your to-do list: time blocking, step by step.',
 desc='A to-do list says what, not when. How to turn it into a realistic day plan with time blocking: real free time, priorities by deadline, a time for every task, and what to do with tasks that don’t fit.',
 lead='A to-do list tells you <em>what</em>, but not <em>when</em>. That’s where good intentions get stuck: the list is long, the day is short, and deciding what to start feels like the hardest task of all. Time blocking turns the list into a plan: each task gets its own time in your calendar.',
 strategy='''
    <h2>Why a list alone doesn’t get things done.</h2>
    <p>Deciding what to do and when is a decision of its own, and often the step where everything stalls. A plan that names a time and a place (“at 9:00, at my desk, I start the report”) is an <em>implementation intention</em>: it hands the decision to the moment itself, which makes it considerably more likely to happen.</p>

    <h2>Time blocking in four steps.</h2>
    <ol>
      <li><strong>Start from real free time.</strong> Look at your calendar, not your hopes: appointments, travel, and a few minutes of breathing room around each of them. Gaps of a few minutes don’t count.</li>
      <li><strong>Pick by urgency, not by mood.</strong> Deadlines first, weighted by how much work is left per remaining day; then what’s due again; then what has waited the longest.</li>
      <li><strong>Give each task a block.</strong> A start time and a length, in the first gap where it fits. Fewer, realistic blocks beat a packed day.</li>
      <li><strong>Make big things small.</strong> If a task fits nowhere today, don’t drop it silently: break it into smaller steps, or work on it in a shorter block.</li>
    </ol>
    <p class="cite">Fogg, B. J. (2009). A behavior model for persuasive design. <i>Proceedings of the 4th International Conference on Persuasive Technology</i>, Article 40. · Gollwitzer, P. M., &amp; Sheeran, P. (2006). Implementation intentions and goal achievement: A meta-analysis of effects and processes. <i>Advances in Experimental Social Psychology, 38</i>, 69–119.</p>
''',
 how=f'''
    <h2>How {V} does it.</h2>
    <p>It takes the first three steps off your hands and shows the result as suggestions in your calendar. Nothing is written until you add it. No black box and no AI, just these rules:</p>
    <ul>
      <li><strong>Which tasks:</strong> open tasks from your list, and recurring tasks a few days before they’re due (their lead time).</li>
      <li><strong>Tasks that need planning first</strong> come as a 30-minute block “Plan: …”.</li>
      <li><strong>Not included:</strong> tasks that already have a block today, and tasks whose smaller steps are still open (the steps come instead).</li>
      <li><strong>Free time:</strong> all calendars you’ve switched on, 5 minutes of room around every appointment, gaps under 15 minutes ignored, between 8:00 and 22:00. Appointments you only want to know about can give their time to the plan: tap one and switch on “I can plan during this”.</li>
      <li><strong>Length:</strong> your estimate rounded up to 5 minutes, or 30 minutes without one, times your learned factor if you accepted one (see <a href="{{estimates}}">why everything takes longer than planned</a>).</li>
      <li><strong>Placement:</strong> by score, each into the earliest gap where it fits, four at a time to start. After five planned days with answers, the number follows what you got done: per hour of free time, plus one, between 2 and 7, and no more minutes than you usually get done (plus a quarter). The planning screen says so, and Settings turns it off. “Suggestion” adds the next one. If 8:00 to 22:00 is full, what’s due today goes into the rest of the day instead (the evening first), so it doesn’t disappear.</li>
    </ul>
    <p>The score adds up like this:</p>
    <table>
      <thead><tr><th>What</th><th>Points</th></tr></thead>
      <tbody>
        <tr><td>Deadline today or already passed</td><td>+100</td></tr>
        <tr><td>Deadline coming up: the more work for the free time left in your calendar before it, the more points</td><td>+20 to +90</td></tr>
        <tr><td>Added in the last two days, with a deadline today or tomorrow (something came up)</td><td>up to +60, less as time passes</td></tr>
        <tr><td>Recurring task due today</td><td>+50, plus 10 for each day it’s overdue, at most +50 more</td></tr>
        <tr><td>Recurring task within its lead time</td><td>+20</td></tr>
        <tr><td>Age: tasks that have waited longer</td><td>+0.5 per day, at most 30 days</td></tr>
        <tr><td>Each time in a row you did it without a block (a habit that happens anyway)</td><td>−10, at most −30</td></tr>
      </tbody>
    </table>
    <p>Only one-off tasks have a deadline; a recurring task counts by its due date. For the deadline points, a task that still needs planning counts as about two hours of work. If your day is already planned and a task is due today, Today offers “Plan it in”, which opens the plan with that task first. You decide what happens: add a suggestion, move it (drag it, or tap it for Earlier / Later), or set it aside for today.</p>
    <p><strong>“Not today” only means today.</strong> It doesn’t push a task down. If you set the same task aside a third time within two weeks, {V} asks once what’s missing, along the three things a behaviour needs (Fogg, 2009): <em>the will</em> (note why it matters, or pair it with something nice), <em>ability</em> (split it into steps, just start for 10 minutes, or get something first), or <em>the right moment</em> ({V} lets you know when your calendar is free for it right now). “Nothing – just not today” changes nothing.</p>
    <p><strong>Doesn’t fit today:</strong> a task longer than any free time left today, or a due task that finds no time at all, is listed under “Doesn’t fit today”, with its length, so it never just goes missing. Tap it to break it into steps or to plan a shorter block anyway.</p>
''')
P[('de', 'suggestions')] = dict(
 title='Time-Blocking: den Tag aus der To-do-Liste planen',
 h1='Den Tag aus der To-do-Liste planen: Time-Blocking Schritt für Schritt.',
 desc='Eine To-do-Liste sagt, was – aber nicht, wann. So wird aus ihr mit Time-Blocking ein machbarer Tagesplan: echte freie Zeit, Prioritäten nach Frist, eine Uhrzeit für jede Aufgabe, und was mit Aufgaben passiert, die nicht passen.',
 lead='Eine To-do-Liste sagt dir, <em>was</em> zu tun ist – aber nicht, <em>wann</em>. Genau da bleiben gute Vorsätze hängen: Die Liste ist lang, der Tag kurz, und zu entscheiden, womit du anfängst, fühlt sich an wie die schwerste Aufgabe von allen. Time-Blocking macht aus der Liste einen Plan: Jede Aufgabe bekommt ihre eigene Zeit im Kalender.',
 strategy='''
    <h2>Warum eine Liste allein nichts erledigt.</h2>
    <p>Zu entscheiden, was du wann machst, ist eine eigene Entscheidung – und oft der Schritt, an dem alles stockt. Ein Plan mit Uhrzeit und Ort („Um 9 Uhr fange ich am Schreibtisch mit dem Bericht an“) ist ein <em>Vorsatz</em> im Sinne der Psychologie, eine Wenn-dann-Planung: Sie gibt die Entscheidung an den Moment selbst ab und macht deutlich wahrscheinlicher, dass es passiert.</p>

    <h2>Time-Blocking in vier Schritten.</h2>
    <ol>
      <li><strong>Geh von echter freier Zeit aus.</strong> Schau in deinen Kalender, nicht auf deine Hoffnungen: Termine, Wege und ein paar Minuten Luft um jeden davon. Lücken von wenigen Minuten zählen nicht.</li>
      <li><strong>Wähl nach Dringlichkeit, nicht nach Laune.</strong> Fristen zuerst, gewichtet danach, wie viel Arbeit pro verbleibendem Tag noch übrig ist; dann, was wieder fällig ist; dann, was am längsten wartet.</li>
      <li><strong>Gib jeder Aufgabe einen Block.</strong> Eine Startzeit und eine Dauer, in der ersten Lücke, in die sie passt. Wenige, realistische Blöcke schlagen einen vollgestopften Tag.</li>
      <li><strong>Mach Großes klein.</strong> Passt eine Aufgabe heute nirgends hin, lass sie nicht stillschweigend fallen: Teil sie in kleinere Schritte oder arbeite in einem kürzeren Block daran.</li>
    </ol>
    <p class="cite">Fogg, B. J. (2009). A behavior model for persuasive design. <i>Proceedings of the 4th International Conference on Persuasive Technology</i>, Article 40. · Gollwitzer, P. M., &amp; Sheeran, P. (2006). Implementation intentions and goal achievement: A meta-analysis of effects and processes. <i>Advances in Experimental Social Psychology, 38</i>, 69–119.</p>
''',
 how=f'''
    <h2>So macht es {V}.</h2>
    <p>Die ersten drei Schritte nimmt sie dir ab und zeigt das Ergebnis als Vorschläge in deinem Kalender. Eingetragen wird nichts, bevor du es selbst einträgst. Keine Blackbox und keine KI, nur diese Regeln:</p>
    <ul>
      <li><strong>Welche Aufgaben:</strong> offene Aufgaben aus deiner Liste und wiederkehrende schon ein paar Tage vor ihrer Fälligkeit (ihre Vorlaufzeit).</li>
      <li><strong>Aufgaben, die erst geplant werden müssen,</strong> kommen als 30-Minuten-Block „Planen: …“.</li>
      <li><strong>Nicht dabei:</strong> Aufgaben, die heute schon einen Block haben, und Aufgaben, deren kleinere Schritte noch offen sind (dann kommen die Schritte).</li>
      <li><strong>Freie Zeit:</strong> alle Kalender, die du eingeschaltet hast, 5 Minuten Luft um jeden Termin, Lücken unter 15 Minuten zählen nicht, zwischen 8 und 22 Uhr. Termine, von denen du nur wissen willst, können ihre Zeit freigeben: antippen und „Ich kann währenddessen planen“ einschalten.</li>
      <li><strong>Dauer:</strong> deine Schätzung, aufgerundet auf 5 Minuten, ohne Schätzung 30 Minuten – mal deinem gelernten Faktor, falls du einen angenommen hast (siehe <a href="{{estimates}}">warum alles länger dauert als geplant</a>).</li>
      <li><strong>Platzierung:</strong> nach Punkten, jede in die früheste Lücke, in die sie passt, zu Beginn vier auf einmal. Nach fünf geplanten Tagen mit Antworten richtet sich die Zahl danach, was du geschafft hast: pro Stunde freier Zeit, plus eins, zwischen 2 und 7, und höchstens so viele Minuten, wie du sonst schaffst (plus ein Viertel). Der Planungsbildschirm sagt das dazu, in den Einstellungen lässt es sich abschalten. „Vorschlag“ holt den nächsten. Ist 8 bis 22 Uhr voll, kommt, was heute fällig ist, in den Rest des Tages (zuerst den Abend) – so verschwindet es nicht.</li>
    </ul>
    <p>Die Punkte setzen sich so zusammen:</p>
    <table>
      <thead><tr><th>Was</th><th>Punkte</th></tr></thead>
      <tbody>
        <tr><td>Frist heute oder schon vorbei</td><td>+100</td></tr>
        <tr><td>Frist naht: je mehr Arbeit für die freie Zeit, die dein Kalender bis dahin noch hat, desto mehr Punkte</td><td>+20 bis +90</td></tr>
        <tr><td>In den letzten zwei Tagen angelegt, mit Frist heute oder morgen (da ist etwas dazwischengekommen)</td><td>bis zu +60, mit der Zeit weniger</td></tr>
        <tr><td>Wiederkehrende Aufgabe heute fällig</td><td>+50, plus 10 für jeden Tag Verzug, höchstens +50 mehr</td></tr>
        <tr><td>Wiederkehrende Aufgabe in ihrer Vorlaufzeit</td><td>+20</td></tr>
        <tr><td>Alter: Aufgaben, die schon länger warten</td><td>+0,5 pro Tag, höchstens 30 Tage</td></tr>
        <tr><td>Jedes Mal in Folge ohne Block erledigt (eine Gewohnheit, die sowieso passiert)</td><td>−10, höchstens −30</td></tr>
      </tbody>
    </table>
    <p>Eine Frist haben nur einmalige Aufgaben; eine wiederkehrende zählt nach ihrer Fälligkeit. Für die Fristpunkte zählt eine Aufgabe, die noch geplant werden muss, als etwa zwei Stunden Arbeit. Ist dein Tag schon geplant und eine Aufgabe heute fällig, bietet „Heute“ „Einplanen“ an – dann öffnet sich der Plan mit dieser Aufgabe zuerst. Was passiert, entscheidest du: Vorschlag eintragen, verschieben (ziehen oder antippen für Früher / Später) oder für heute zurücklegen.</p>
    <p><strong>„Nicht heute“ heißt nur: heute nicht.</strong> Die Aufgabe rutscht dadurch nicht nach hinten. Legst du dieselbe Aufgabe innerhalb von zwei Wochen zum dritten Mal zurück, fragt {V} einmal, was gerade fehlt – entlang der drei Dinge, die ein Verhalten braucht (Fogg, 2009): <em>die Lust</em> (notieren, wofür es gut ist, oder es mit etwas Schönem verbinden), <em>die Fähigkeit</em> (in Schritte teilen, nur 10 Minuten anfangen oder erst etwas besorgen) oder <em>der richtige Moment</em> ({V} meldet sich, wenn dein Kalender gerade lang genug frei ist). „Nichts – einfach nicht heute“ ändert nichts.</p>
    <p><strong>Passt heute nicht:</strong> Eine Aufgabe, die länger ist als jede freie Zeit, die heute noch bleibt, oder eine fällige, die gar keine Zeit mehr findet, steht mit ihrer Dauer unter „Passt heute nicht“ – so geht nichts einfach verloren. Tipp darauf, um sie in Schritte zu teilen oder trotzdem einen kürzeren Block einzuplanen.</p>
''')

# ------------------------------------------------------------------ look-ahead
P[('en', 'lookahead')] = dict(
 title='Time blindness: a short look-ahead so nothing sneaks up on you',
 h1='See what’s coming: a short look-ahead against time blindness.',
 desc='When the future doesn’t feel real until it’s here, appointments sneak up and preparation comes too late. A two-minute look-ahead at tomorrow and the same weekday 1, 2 and 4 weeks out, with one quick question so it sticks.',
 lead='Some things only feel real once they’re here: the dentist next Tuesday, the deadline in two weeks, the birthday you still need a present for. Often called <em>time blindness</em>, it means things sneak up on you and preparation starts too late. The answer isn’t a bigger calendar, but a short, regular look at the right few days.',
 strategy='''
    <h2>Why the future is easy to miss.</h2>
    <p>Remembering to do something later is its own kind of memory, <em>prospective memory</em>, and it depends on cues: something has to bring the future to mind at the right moment. A full weekly review is a lot to ask on a busy morning, and an app badge is easy to ignore. Time perception also differs between people: a meta-analysis found that children and adolescents with ADHD judge durations less accurately than their peers.</p>

    <h2>A look-ahead that fits into the morning.</h2>
    <ol>
      <li><strong>Glance at a few fixed points:</strong> tomorrow, and the same weekday in one, two and four weeks. Four short looks instead of a whole month.</li>
      <li><strong>Turn appointments into preparation early.</strong> If the dentist needs a form or the presentation needs slides, write that down now as its own task, with the day as its deadline.</li>
      <li><strong>Recall instead of reread.</strong> Ask yourself one question: “When is the dentist?” Actively recalling something stores it better than looking at it again.</li>
      <li><strong>Do it every day, briefly.</strong> Two minutes, always at the same point of your routine, beat one long session you skip.</li>
    </ol>
    <p class="cite">McDaniel, M. A., &amp; Einstein, G. O. (2007). <i>Prospective memory: An overview and synthesis of an emerging field.</i> Sage. · Roediger, H. L., &amp; Karpicke, J. D. (2006). Test-enhanced learning. <i>Psychological Science, 17</i>(3), 249–255. · Zheng, Q., Wang, X., Chiu, K. Y., &amp; Shum, K. K. (2022). Time perception deficits in children and adolescents with ADHD: A meta-analysis. <i>Journal of Attention Disorders, 26</i>(2), 267–281.</p>
''',
 how=f'''
    <h2>How {V} does it.</h2>
    <p>The look-ahead is the last step of every morning plan, on one screen:</p>
    <ul>
      <li><strong>Four sections:</strong> tomorrow, in 1 week, in 2 weeks and in 4 weeks, each with that day’s appointments.</li>
      <li><strong>Due by then:</strong> open tasks whose deadline falls on or before a section’s day (and after the previous one) show up there, so every task appears once, where it matters.</li>
      <li><strong>Doing something about it:</strong> the button next to an appointment offers a prep task (“Prepare: …”, with that day as its deadline, so it competes in your morning suggestions in time), a <strong>buffer</strong> before or after it (15 minutes to 2 hours in your calendar, for getting there or getting ready), or a <strong>lighter day</strong> before or after it: that day starts with half the usual suggestions. “Task for this day” adds any other task due that day.</li>
      <li><strong>Earlier is easier:</strong> a task due by a coming day can go into today right there (“Today”), in the first free time where it fits.</li>
      <li><strong>One quick question:</strong> at the end, “When is …?” about one of the appointments, answered with Tomorrow / In 1, 2 or 4 weeks.</li>
      <li><strong>No score, no streak:</strong> a wrong answer simply brings a different appointment. Without an appointment to ask about, scrolling to the end is enough.</li>
    </ul>
    <p>Then you’re done, and if the apps that pull you away were paused, they’re back.</p>
''')
P[('de', 'lookahead')] = dict(
 title='Zeitblindheit: ein kurzer Blick voraus, damit dich nichts überrascht',
 h1='Sehen, was kommt: ein kurzer Blick voraus gegen Zeitblindheit.',
 desc='Wenn sich die Zukunft erst echt anfühlt, wenn sie da ist, überraschen Termine und die Vorbereitung kommt zu spät. Ein zweiminütiger Blick auf morgen und denselben Wochentag in 1, 2 und 4 Wochen – mit einer kurzen Frage, damit er hängen bleibt.',
 lead='Manches fühlt sich erst echt an, wenn es da ist: der Zahnarzt am nächsten Dienstag, die Frist in zwei Wochen, der Geburtstag, für den noch ein Geschenk fehlt. Oft <em>Zeitblindheit</em> genannt, heißt das: Dinge überraschen dich, und die Vorbereitung beginnt zu spät. Die Antwort ist kein größerer Kalender, sondern ein kurzer, regelmäßiger Blick auf die richtigen paar Tage.',
 strategy='''
    <h2>Warum die Zukunft so leicht untergeht.</h2>
    <p>Sich daran zu erinnern, später etwas zu tun, ist eine eigene Art von Gedächtnis – das <em>prospektive Gedächtnis</em> –, und es braucht Hinweisreize: Irgendetwas muss dir die Zukunft im richtigen Moment ins Bewusstsein holen. Ein kompletter Wochenrückblick ist an einem vollen Morgen viel verlangt, und ein App-Symbol mit Zähler ist leicht zu übersehen. Dazu kommt: Zeit wird unterschiedlich wahrgenommen. Eine Metaanalyse fand, dass Kinder und Jugendliche mit ADHS Zeitdauern ungenauer einschätzen als Gleichaltrige.</p>

    <h2>Ein Blick voraus, der in den Morgen passt.</h2>
    <ol>
      <li><strong>Schau auf ein paar feste Punkte:</strong> morgen und denselben Wochentag in einer, zwei und vier Wochen. Vier kurze Blicke statt eines ganzen Monats.</li>
      <li><strong>Mach aus Terminen früh Vorbereitung.</strong> Braucht der Zahnarzt ein Formular oder der Vortrag Folien, schreib das jetzt als eigene Aufgabe auf, mit dem Tag als Frist.</li>
      <li><strong>Abrufen statt nachlesen.</strong> Stell dir eine Frage: „Wann ist der Zahnarzt?“ Etwas aktiv abzurufen speichert es besser, als es noch einmal anzusehen.</li>
      <li><strong>Jeden Tag, kurz.</strong> Zwei Minuten, immer an derselben Stelle deiner Routine, schlagen eine lange Runde, die du ausfallen lässt.</li>
    </ol>
    <p class="cite">McDaniel, M. A., &amp; Einstein, G. O. (2007). <i>Prospective memory: An overview and synthesis of an emerging field.</i> Sage. · Roediger, H. L., &amp; Karpicke, J. D. (2006). Test-enhanced learning. <i>Psychological Science, 17</i>(3), 249–255. · Zheng, Q., Wang, X., Chiu, K. Y., &amp; Shum, K. K. (2022). Time perception deficits in children and adolescents with ADHD: A meta-analysis. <i>Journal of Attention Disorders, 26</i>(2), 267–281.</p>
''',
 how=f'''
    <h2>So macht es {V}.</h2>
    <p>Der Blick voraus ist der letzte Schritt jeder Morgenplanung, auf einem einzigen Bildschirm:</p>
    <ul>
      <li><strong>Vier Abschnitte:</strong> morgen, in 1 Woche, in 2 Wochen und in 4 Wochen, jeweils mit den Terminen dieses Tages.</li>
      <li><strong>Bis dahin fällig:</strong> Offene Aufgaben, deren Frist auf den Tag eines Abschnitts oder davor fällt (und nach dem vorigen), stehen dort – so taucht jede Aufgabe einmal auf, an der Stelle, an der sie zählt.</li>
      <li><strong>Etwas tun:</strong> Der Knopf neben einem Termin bietet eine Vorbereitungsaufgabe an („Vorbereiten: …“, mit diesem Tag als Frist, sodass sie rechtzeitig in deinen Morgenvorschlägen mitläuft), einen <strong>Puffer</strong> davor oder danach (15 Minuten bis 2 Stunden im Kalender, für den Weg oder zum Ankommen) oder einen <strong>leichteren Tag</strong> davor oder danach: Dieser Tag beginnt mit halb so vielen Vorschlägen. „Aufgabe für diesen Tag“ legt jede andere Aufgabe an, die an diesem Tag fällig ist.</li>
      <li><strong>Früher ist leichter:</strong> Eine Aufgabe, die bis zu einem kommenden Tag fällig ist, kommt direkt dort in den heutigen Tag („Heute“) – in die erste freie Zeit, in die sie passt.</li>
      <li><strong>Eine kurze Frage:</strong> Zum Schluss „Wann ist …?“ zu einem der Termine, mit den Antworten Morgen / In 1, 2 oder 4 Wochen.</li>
      <li><strong>Keine Punkte, keine Serie:</strong> Eine falsche Antwort bringt einfach einen anderen Termin. Gibt es keinen Termin zum Fragen, reicht es, bis zum Ende zu scrollen.</li>
    </ul>
    <p>Dann bist du fertig – und falls die Apps, die dich sonst wegziehen, pausiert waren, sind sie wieder da.</p>
''')

# ------------------------------------------------------------------ estimates
P[('en', 'estimates')] = dict(
 title='Why everything takes longer than planned – and how to estimate time better',
 h1='Why everything takes longer than planned – and how to estimate time better.',
 desc='The planning fallacy: why we underestimate how long tasks take, and what actually helps – comparing plans with what really happened, a personal correction factor, smaller steps and buffers.',
 lead='Thirty minutes for the email that takes an hour, an afternoon for the report that takes three. If your plans keep running over, you’re not bad at planning: underestimating time is so common that it has a name, the <em>planning fallacy</em>. The good news is that it can be corrected, with feedback rather than willpower.',
 strategy='''
    <h2>Why we underestimate.</h2>
    <p>When we estimate, we imagine the task going smoothly and overlook interruptions, setup and the parts we forgot. We also tend to remember past tasks as shorter than they really were, so experience alone doesn’t fix it. Telling yourself to “be more realistic” rarely helps.</p>

    <h2>What does help.</h2>
    <ol>
      <li><strong>Compare plan and reality.</strong> After a task, note roughly how it went: shorter, about right or longer than planned. A quick, honest answer is enough; no stopwatch.</li>
      <li><strong>Find your personal factor.</strong> After a handful of tasks, a pattern shows: maybe your 30 minutes tend to be 40. Use the middle value (the median), so one unusual day doesn’t throw it off.</li>
      <li><strong>Plan with it, kindly.</strong> Multiply new estimates by your factor. It isn’t a verdict, just information about how your days really go.</li>
      <li><strong>Make big tasks smaller and leave room.</strong> Small steps are easier to estimate, and a few minutes between blocks absorb what you couldn’t foresee.</li>
    </ol>
    <p class="cite">Buehler, R., Griffin, D., &amp; Ross, M. (1994). Exploring the “planning fallacy”: Why people underestimate their task completion times. <i>Journal of Personality and Social Psychology, 67</i>(3), 366–381. · Roy, M. M., Christenfeld, N. J. S., &amp; McKenzie, C. R. M. (2005). Underestimating the duration of future events: Memory incorrectly used or memory bias? <i>Psychological Bulletin, 131</i>(5), 738–756.</p>
''',
 how=f'''
    <h2>How {V} does it.</h2>
    <ul>
      <li><strong>A short check-in after each block:</strong> a silent notification asks how it went: Done, Partly or Not done.</li>
      <li><strong>One more question:</strong> after Done, it asks “compared to the plan?”: Shorter, About right or Longer; after Partly, how much is left (15 min, as much again, or your own estimate). Both answers are optional.</li>
      <li><strong>Done another way?</strong> Ticking off a block on the Today screen asks the same question. A task you finish from the list without a block asks “How long did it take?” instead. Skip is always there.</li>
      <li><strong>Only partly done?</strong> Tap the block on the Today screen, or the task in the list, and choose “Partly done”. It asks how much is left, from 15 minutes to 4 hours or any amount you type, and from then on only that is planned. A task that turned out much bigger can be broken down right there.</li>
      <li><strong>Missed one?</strong> Unanswered check-ins disappear after 12 hours and show up the next morning on the Yesterday screen. You can change answers there, too.</li>
      <li><strong>What it records:</strong> “shorter” counts as about three quarters of the block, “about right” as the block, “longer” as about one and a half times the block. Without an answer, the block counts as planned.</li>
      <li><strong>When it offers a factor:</strong> after at least 10 answers (Done, for tasks with an estimate; tasks done without a block count too), it takes the median ratio of time taken to time estimated. If that differs from the current factor by at least 10 %, the Today screen offers it, for example “your 30 minutes tend to be 40”.</li>
      <li><strong>You decide:</strong> only if you accept do suggestions plan with it. If you decline, it asks again only after 10 more answers. You can reset it under Settings → Planning.</li>
    </ul>
    <p>It never changes your estimates behind your back, and none of this leaves your phone. For tasks that come back regularly, the same answers also adjust that one task (see <a href="{{recurring}}">recurring tasks you keep putting off</a>).</p>
''')
P[('de', 'estimates')] = dict(
 title='Warum alles länger dauert als geplant – und wie du Zeit besser schätzt',
 h1='Warum alles länger dauert als geplant – und wie du Zeit besser schätzt.',
 desc='Der Planungsfehlschluss: warum wir unterschätzen, wie lange Aufgaben dauern, und was wirklich hilft – Plan und Wirklichkeit vergleichen, ein persönlicher Korrekturfaktor, kleinere Schritte und Puffer.',
 lead='Eine halbe Stunde für die Mail, die dann eine Stunde dauert, ein Nachmittag für den Bericht, der drei braucht. Wenn deine Pläne ständig überziehen, bist du nicht schlecht im Planen: Zeit zu unterschätzen ist so verbreitet, dass es einen Namen hat – den <em>Planungsfehlschluss</em> (<i lang="en">planning fallacy</i>). Die gute Nachricht: Er lässt sich korrigieren – mit Rückmeldung statt Willenskraft.',
 strategy='''
    <h2>Warum wir unterschätzen.</h2>
    <p>Beim Schätzen stellen wir uns vor, dass alles glattläuft, und übersehen Unterbrechungen, Vorbereitung und die Teile, an die wir nicht gedacht haben. Außerdem haben wir frühere Aufgaben oft kürzer in Erinnerung, als sie waren – Erfahrung allein behebt das also nicht. Sich vorzunehmen, „realistischer“ zu sein, hilft selten.</p>

    <h2>Was hilft.</h2>
    <ol>
      <li><strong>Vergleich Plan und Wirklichkeit.</strong> Notier nach einer Aufgabe grob, wie es lief: kürzer, wie geplant oder länger. Eine schnelle, ehrliche Antwort reicht, keine Stoppuhr.</li>
      <li><strong>Find deinen persönlichen Faktor.</strong> Nach einer Handvoll Aufgaben zeigt sich ein Muster: Vielleicht werden deine 30 Minuten meist 40. Nimm den mittleren Wert (den Median), dann bringt ihn ein ungewöhnlicher Tag nicht durcheinander.</li>
      <li><strong>Plan freundlich damit.</strong> Multiplizier neue Schätzungen mit deinem Faktor. Er ist kein Urteil, nur eine Information darüber, wie deine Tage wirklich laufen.</li>
      <li><strong>Mach große Aufgaben kleiner und lass Luft.</strong> Kleine Schritte sind leichter zu schätzen, und ein paar Minuten zwischen den Blöcken fangen auf, was du nicht vorhersehen konntest.</li>
    </ol>
    <p class="cite">Buehler, R., Griffin, D., &amp; Ross, M. (1994). Exploring the “planning fallacy”: Why people underestimate their task completion times. <i>Journal of Personality and Social Psychology, 67</i>(3), 366–381. · Roy, M. M., Christenfeld, N. J. S., &amp; McKenzie, C. R. M. (2005). Underestimating the duration of future events: Memory incorrectly used or memory bias? <i>Psychological Bulletin, 131</i>(5), 738–756.</p>
''',
 how=f'''
    <h2>So macht es {V}.</h2>
    <ul>
      <li><strong>Eine kurze Rückfrage nach jedem Block:</strong> Eine lautlose Benachrichtigung fragt, wie es lief: Erledigt, Teilweise oder Nicht erledigt.</li>
      <li><strong>Noch eine Frage:</strong> Nach Erledigt fragt sie „Im Vergleich zum Plan?“: Kürzer, Wie geplant oder Länger; nach Teilweise, wie viel noch übrig ist (15 Min., noch mal so viel oder eine eigene Schätzung). Beide Antworten sind freiwillig.</li>
      <li><strong>Anders erledigt?</strong> Hakst du einen Block auf dem Heute-Bildschirm ab, kommt dieselbe Frage. Erledigst du eine Aufgabe ohne Block aus der Liste, fragt es stattdessen „Wie lange hat es gedauert?“. Überspringen geht immer.</li>
      <li><strong>Nur teilweise geschafft?</strong> Tippe auf den Block auf dem Heute-Bildschirm oder auf die Aufgabe in der Liste und wähle „Teilweise erledigt“. Es fragt, wie viel noch übrig ist, von 15 Minuten bis 4 Stunden oder beliebig eingetippt, und plant ab dann nur noch das. Ist eine Aufgabe viel größer geworden, kannst du sie gleich dort aufteilen.</li>
      <li><strong>Eine verpasst?</strong> Unbeantwortete Rückfragen verschwinden nach 12 Stunden und tauchen am nächsten Morgen auf dem Bildschirm „Gestern“ auf. Dort kannst du Antworten auch ändern.</li>
      <li><strong>Was festgehalten wird:</strong> „Kürzer“ zählt als etwa drei Viertel des Blocks, „Wie geplant“ als der Block, „Länger“ als etwa das Anderthalbfache. Ohne Antwort zählt der Block wie geplant.</li>
      <li><strong>Wann es einen Faktor anbietet:</strong> Nach mindestens 10 Antworten (Erledigt, bei Aufgaben mit Schätzung; ohne Block erledigte zählen mit) bildet es den Median aus gebrauchter zu geschätzter Zeit. Weicht er um mindestens 10 % vom aktuellen Faktor ab, bietet der Heute-Bildschirm ihn an, etwa „Deine 30 Minuten werden meist 40“.</li>
      <li><strong>Du entscheidest:</strong> Nur wenn du zustimmst, planen Vorschläge damit. Lehnst du ab, fragt es erst nach 10 weiteren Antworten wieder. Zurücksetzen kannst du ihn unter Einstellungen → Planung.</li>
    </ul>
    <p>Es ändert deine Schätzungen nie hinter deinem Rücken, und nichts davon verlässt dein Handy. Bei Aufgaben, die regelmäßig wiederkommen, passen dieselben Antworten auch genau diese Aufgabe an (siehe <a href="{{recurring}}">wiederkehrende Aufgaben, die liegen bleiben</a>).</p>
''')

# ------------------------------------------------------------------ recurring
REC_TABLE_EN = '''    <table>
      <thead><tr><th>If …</th><th>then …</th><th>at most</th></tr></thead>
      <tbody>
        <tr><td>it took longer than planned (by more than 10 %) in 2 of the last 3 times</td><td>the estimate grows by a quarter, rounded up to 5 minutes</td><td>twice your original estimate</td></tr>
        <tr><td>it was done a day or more late in 3 of the last 4 times</td><td>it’s suggested one day earlier (lead time +1 day)</td><td>one day less than the interval (6 days on fixed schedules)</td></tr>
        <tr><td>it’s still late although the lead time is at its limit</td><td>the interval grows by a day (only “after completion” tasks)</td><td>twice your original interval</td></tr>
        <tr><td>it was on time the last 4 times</td><td>the lead time shrinks by a day</td><td>0 days</td></tr>
      </tbody>
    </table>'''
REC_TABLE_DE = '''    <table>
      <thead><tr><th>Wenn …</th><th>dann …</th><th>höchstens</th></tr></thead>
      <tbody>
        <tr><td>sie 2 der letzten 3 Male länger als geplant gedauert hat (um mehr als 10 %)</td><td>wächst die Schätzung um ein Viertel, aufgerundet auf 5 Minuten</td><td>das Doppelte deiner ursprünglichen Schätzung</td></tr>
        <tr><td>sie 3 der letzten 4 Male einen Tag oder mehr zu spät erledigt wurde</td><td>wird sie einen Tag früher vorgeschlagen (Vorlaufzeit +1 Tag)</td><td>ein Tag weniger als der Abstand (bei festem Rhythmus 6 Tage)</td></tr>
        <tr><td>sie weiter zu spät ist, obwohl die Vorlaufzeit am Limit ist</td><td>wächst der Abstand um einen Tag (nur bei „nach Erledigung“)</td><td>das Doppelte deines ursprünglichen Abstands</td></tr>
        <tr><td>sie die letzten 4 Male pünktlich war</td><td>schrumpft die Vorlaufzeit um einen Tag</td><td>0 Tage</td></tr>
      </tbody>
    </table>'''
P[('en', 'recurring')] = dict(
 title='Recurring tasks you keep putting off: adjust the plan, not your willpower',
 h1='Recurring tasks you keep putting off: adjust the plan, not your willpower.',
 desc='Watering the plants, the weekly shop, the tax folder: when recurring tasks keep running late, change the plan – start earlier, allow realistic time, or space them out. How, and how Vorsatz does it automatically.',
 lead='Watering the plants, the weekly shop, the tax folder: recurring tasks rarely go exactly as planned. If one keeps slipping, that’s not a character flaw. It’s information: the task needs more time, an earlier start, or a little more space between rounds.',
 strategy='''
    <h2>Read lateness as a signal.</h2>
    <p>A task that’s late again and again usually doesn’t fail for lack of willpower, but because the plan doesn’t match how it really goes. Adjusting the plan keeps it achievable, and achievable plans are the ones that keep you motivated.</p>

    <h2>Four adjustments that help.</h2>
    <ol>
      <li><strong>Start earlier.</strong> Let the task show up a few days before it’s due (a lead time), so there’s room to fit it in.</li>
      <li><strong>Allow realistic time.</strong> If it keeps taking longer, plan it longer.</li>
      <li><strong>Space it out, if that’s fine.</strong> For tasks that only need doing “a while after the last time”, count the next date from when you actually did it, and stretch the interval if it keeps coming too soon.</li>
      <li><strong>Review after a few rounds, not every time.</strong> One bad week isn’t a pattern; three or four rounds are.</li>
    </ol>
    <p class="cite">Ryan, R. M., &amp; Deci, E. L. (2000). Self-determination theory and the facilitation of intrinsic motivation, social development, and well-being. <i>American Psychologist, 55</i>(1), 68–78.</p>
''',
 how=f'''
    <h2>How {V} does it.</h2>
    <p>Recurring tasks repeat either on a <strong>fixed schedule</strong> (every Monday) or <strong>after completion</strong> (3 days after you last did it). Each time you complete one, {V} notes how many days late it was, how long it was planned for and, if you answered the check-in, how long it took (<a href="{{estimates}}">Shorter / About right / Longer</a>). After at least 3 completions since the last change, it checks:</p>
{REC_TABLE_EN}
    <ul>
      <li>Every change comes with a short note that says why (“because it took longer 2 of the last 3 times”) and an <strong>Undo</strong>; the task’s summary shows it too.</li>
      <li>Estimates and intervals are never shortened automatically.</li>
      <li>After each change, counting starts over, so it doesn’t adjust every time.</li>
      <li>If you change the estimate or interval yourself, that becomes the new starting point.</li>
    </ul>
''')
P[('de', 'recurring')] = dict(
 title='Wiederkehrende Aufgaben, die liegen bleiben: Passe den Plan an, nicht deine Willenskraft',
 h1='Wiederkehrende Aufgaben, die liegen bleiben: Passe den Plan an, nicht deine Willenskraft.',
 desc='Pflanzen gießen, Wocheneinkauf, Steuerordner: Wenn wiederkehrende Aufgaben ständig zu spät dran sind, ändere den Plan – früher anfangen, realistische Zeit, mehr Abstand. Wie das geht und wie Vorsatz es automatisch macht.',
 lead='Pflanzen gießen, Wocheneinkauf, Steuerordner: Wiederkehrende Aufgaben laufen selten genau nach Plan. Rutscht eine immer wieder nach hinten, ist das kein Charakterfehler, sondern eine Information: Die Aufgabe braucht mehr Zeit, einen früheren Start oder etwas mehr Abstand zwischen den Runden.',
 strategy='''
    <h2>Lies Verspätung als Signal.</h2>
    <p>Eine Aufgabe, die immer wieder zu spät dran ist, scheitert meist nicht an Willenskraft, sondern daran, dass der Plan nicht zum echten Verlauf passt. Den Plan anzupassen hält ihn machbar – und machbare Pläne sind die, die motivieren.</p>

    <h2>Vier Anpassungen, die helfen.</h2>
    <ol>
      <li><strong>Früher anfangen.</strong> Lass die Aufgabe schon ein paar Tage vor ihrer Fälligkeit auftauchen (eine Vorlaufzeit), damit Platz bleibt, sie unterzubringen.</li>
      <li><strong>Realistische Zeit einplanen.</strong> Dauert sie immer länger, plan sie länger.</li>
      <li><strong>Mehr Abstand, wenn das passt.</strong> Bei Aufgaben, die nur „eine Weile nach dem letzten Mal“ dran sind, zähl den nächsten Termin ab dem Tag, an dem du sie wirklich erledigt hast – und streck den Abstand, wenn sie ständig zu früh wiederkommt.</li>
      <li><strong>Nach ein paar Runden prüfen, nicht jedes Mal.</strong> Eine schlechte Woche ist kein Muster; drei oder vier Runden schon.</li>
    </ol>
    <p class="cite">Ryan, R. M., &amp; Deci, E. L. (2000). Self-determination theory and the facilitation of intrinsic motivation, social development, and well-being. <i>American Psychologist, 55</i>(1), 68–78.</p>
''',
 how=f'''
    <h2>So macht es {V}.</h2>
    <p>Wiederkehrende Aufgaben wiederholen sich entweder <strong>nach festem Rhythmus</strong> (jeden Montag) oder <strong>nach Erledigung</strong> (3 Tage nach dem letzten Mal). Jedes Mal, wenn du eine erledigst, merkt sich {V}, wie viele Tage zu spät das war, wie lange sie geplant war und – falls du die Rückfrage beantwortet hast – wie lange sie gedauert hat (<a href="{{estimates}}">Kürzer / Wie geplant / Länger</a>). Nach mindestens 3 Erledigungen seit der letzten Änderung prüft es:</p>
{REC_TABLE_DE}
    <ul>
      <li>Jede Änderung kommt mit einem kurzen Hinweis, der sagt, warum („weil es 2 der letzten 3 Male länger gedauert hat“), und mit <strong>Rückgängig</strong>; auch die Übersicht der Aufgabe zeigt sie.</li>
      <li>Schätzung und Abstand werden nie automatisch verkürzt.</li>
      <li>Nach jeder Änderung beginnt das Zählen von vorn – es passt also nicht jedes Mal etwas an.</li>
      <li>Änderst du Schätzung oder Abstand selbst, ist das der neue Ausgangspunkt.</li>
    </ul>
''')

# ------------------------------------------------------------------ evening
P[('en', 'evening')] = dict(
 title='Plan tomorrow tonight: a short evening planning routine that sticks',
 h1='Plan tomorrow tonight: a short evening routine that sticks.',
 desc='Planning the next day the evening before means the morning starts with doing, not deciding. How to keep it to five minutes, find a time that fits your rhythm, and check the plan quickly in the morning.',
 lead='Mornings are full: getting up, getting ready, and the phone already pulling at you. Planning the next day the evening before moves the deciding to a calmer moment. Then the morning starts with doing, not with weighing options.',
 strategy='''
    <h2>Why the evening works.</h2>
    <p>In the evening you know what’s left over from today and what tomorrow holds, and nothing urgent is pulling at you yet. Decisions made then are waiting for you in the morning as a plan with times, the kind of if-then plan that makes starting much easier.</p>

    <h2>Keeping it short and regular.</h2>
    <ol>
      <li><strong>Five minutes, not an hour.</strong> Pick a few things, give them times, done.</li>
      <li><strong>A cue at a time that suits you.</strong> A reminder only helps if it comes when you can act on it, so take the time you naturally plan anyway, not an ideal you never keep.</li>
      <li><strong>Ask once, then let go.</strong> One reminder, at most one follow-up; a reminder that nags becomes noise.</li>
      <li><strong>A quick check in the morning.</strong> Has anything changed overnight? Adjust, then start.</li>
    </ol>
    <p class="cite">Fogg, B. J. (2009). A behavior model for persuasive design. <i>Proceedings of the 4th International Conference on Persuasive Technology</i>, Article 40. · Gollwitzer, P. M., &amp; Sheeran, P. (2006). Implementation intentions and goal achievement: A meta-analysis of effects and processes. <i>Advances in Experimental Social Psychology, 38</i>, 69–119.</p>
''',
 how=f'''
    <h2>How {V} does it.</h2>
    <ul>
      <li><strong>The reminder:</strong> one notification in the evening, “Plan tomorrow now?”, with Plan tomorrow, In 30 min and Dismiss. “In 30 min” asks once more, and that’s it. If tomorrow is already planned, there’s no reminder at all.</li>
      <li><strong>Its time:</strong> {V} notes when you start planning tomorrow in the evening, however you start it. The reminder comes at the median of your last 7 start times, so one late night doesn’t move it much. A start after midnight counts as a late evening, and “Plan tomorrow” then still means the coming morning.</li>
      <li><strong>Its limits:</strong> always between 17:00 and 23:00; at 20:00 until there are 3 evenings to go on.</li>
      <li><strong>Your control:</strong> Settings → Planning shows the current time and whether it’s learned; you can reset it there.</li>
      <li><strong>The morning after:</strong> instead of a whole planning session, a short re-check (has anything changed overnight?), then the look ahead, and you’re done.</li>
    </ul>
''')
P[('de', 'evening')] = dict(
 title='Morgen schon heute Abend planen: eine kurze Abendroutine, die bleibt',
 h1='Morgen schon heute Abend planen: eine kurze Abendroutine, die bleibt.',
 desc='Den nächsten Tag am Vorabend zu planen heißt: Der Morgen beginnt mit Tun statt mit Entscheiden. Wie du es bei fünf Minuten hältst, eine Uhrzeit findest, die zu deinem Rhythmus passt, und den Plan morgens kurz prüfst.',
 lead='Morgens ist viel los: aufstehen, fertig werden, und das Handy zieht schon an dir. Den nächsten Tag am Vorabend zu planen verlegt das Entscheiden in einen ruhigeren Moment. Dann beginnt der Morgen mit Tun statt mit Abwägen.',
 strategy='''
    <h2>Warum der Abend funktioniert.</h2>
    <p>Am Abend weißt du, was von heute übrig ist und was morgen ansteht, und noch zieht nichts Dringendes an dir. Entscheidungen, die du dann triffst, warten am Morgen als Plan mit Uhrzeiten auf dich – genau die Art Wenn-dann-Plan, die das Anfangen deutlich leichter macht.</p>

    <h2>Kurz und regelmäßig.</h2>
    <ol>
      <li><strong>Fünf Minuten, keine Stunde.</strong> Ein paar Dinge auswählen, Uhrzeiten geben, fertig.</li>
      <li><strong>Ein Anstoß zu einer Zeit, die zu dir passt.</strong> Eine Erinnerung hilft nur, wenn sie kommt, wenn du auch handeln kannst – nimm also die Zeit, zu der du sowieso planst, nicht ein Ideal, das du nie einhältst.</li>
      <li><strong>Einmal fragen, dann loslassen.</strong> Eine Erinnerung, höchstens eine Nachfrage; eine nörgelnde Erinnerung wird zu Rauschen.</li>
      <li><strong>Morgens kurz abgleichen.</strong> Hat sich über Nacht etwas geändert? Anpassen, loslegen.</li>
    </ol>
    <p class="cite">Fogg, B. J. (2009). A behavior model for persuasive design. <i>Proceedings of the 4th International Conference on Persuasive Technology</i>, Article 40. · Gollwitzer, P. M., &amp; Sheeran, P. (2006). Implementation intentions and goal achievement: A meta-analysis of effects and processes. <i>Advances in Experimental Social Psychology, 38</i>, 69–119.</p>
''',
 how=f'''
    <h2>So macht es {V}.</h2>
    <ul>
      <li><strong>Die Erinnerung:</strong> eine Benachrichtigung am Abend, „Morgen jetzt planen?“, mit Morgen planen, In 30 Min. und Schließen. „In 30 Min.“ fragt noch ein einziges Mal, mehr nicht. Ist morgen schon geplant, kommt gar keine Erinnerung.</li>
      <li><strong>Ihre Uhrzeit:</strong> {V} merkt sich, wann du abends mit der Planung für morgen anfängst – egal wie. Die Erinnerung kommt zum Median deiner letzten 7 Startzeiten; ein einzelner später Abend verschiebt sie also kaum. Ein Start nach Mitternacht zählt als später Abend, und „Morgen planen“ meint dann immer noch den kommenden Morgen.</li>
      <li><strong>Ihre Grenzen:</strong> immer zwischen 17 und 23 Uhr; um 20 Uhr, solange es noch keine 3 Abende gibt.</li>
      <li><strong>Deine Kontrolle:</strong> Unter Einstellungen → Planung siehst du die aktuelle Uhrzeit und ob sie gelernt ist; dort kannst du sie auch zurücksetzen.</li>
      <li><strong>Am Morgen danach:</strong> statt einer ganzen Planung ein kurzer Abgleich (hat sich über Nacht etwas geändert?), dann der Blick voraus, und fertig.</li>
    </ul>
''')

# ------------------------------------------------------------------ resolutions (D-109)
RES_CITE_1 = '<p class="cite">Norcross, J. C., Mrykalo, M. S., &amp; Blagys, M. D. (2002). Auld lang syne: Success predictors, change processes, and self-reported outcomes of New Year’s resolvers and nonresolvers. <i>Journal of Clinical Psychology, 58</i>(4), 397–405. <a href="https://doi.org/10.1002/jclp.1151">doi:10.1002/jclp.1151</a> · Sheeran, P. (2002). Intention–behavior relations: A conceptual and empirical review. <i>European Review of Social Psychology, 12</i>(1), 1–36. <a href="https://doi.org/10.1080/14792772143000003">doi:10.1080/14792772143000003</a> · Sheeran, P., &amp; Webb, T. L. (2016). The intention–behavior gap. <i>Social and Personality Psychology Compass, 10</i>(9), 503–518.</p>'
RES_CITE_2 = '<p class="cite">Oscarsson, M., Carlbring, P., Andersson, G., &amp; Rozental, A. (2020). A large-scale experiment on New Year’s resolutions: Approach-oriented goals are more successful than avoidance-oriented goals. <i>PLOS ONE, 15</i>(12), e0234097. <a href="https://doi.org/10.1371/journal.pone.0234097">doi:10.1371/journal.pone.0234097</a> · Gollwitzer, P. M., &amp; Sheeran, P. (2006). Implementation intentions and goal achievement: A meta-analysis of effects and processes. <i>Advances in Experimental Social Psychology, 38</i>, 69–119. · Lally, P., van Jaarsveld, C. H. M., Potts, H. W. W., &amp; Wardle, J. (2010). How are habits formed: Modelling habit formation in the real world. <i>European Journal of Social Psychology, 40</i>(6), 998–1009. <a href="https://doi.org/10.1002/ejsp.674">doi:10.1002/ejsp.674</a> · Dai, H., Milkman, K. L., &amp; Riis, J. (2014). The fresh start effect: Temporal landmarks motivate aspirational behavior. <i>Management Science, 60</i>(10), 2563–2582. <a href="https://doi.org/10.1287/mnsc.2014.1901">doi:10.1287/mnsc.2014.1901</a></p>'

P[('en', 'resolutions')] = dict(
 title='Keeping New Year’s resolutions: why good intentions fail, and what helps',
 h1='Keeping your resolutions: why good intentions fail, and what helps.',
 desc='New Year’s resolutions and other good intentions often fade, rarely for lack of willpower. What research says about the gap between intending and doing, five things that help, and how Vorsatz gives a resolution a time and a place.',
 lead='Exercise more, finally sort the paperwork, read in the evening instead of scrolling: on January 1st it all feels within reach. A few weeks later, everyday life has filled the space again. That isn’t a flaw in your character. Good intentions usually fail at the same point: between deciding and doing.',
 strategy=f"""
    <h2>Why good intentions fade.</h2>
    <p>Making a resolution does help. In one study, 46&nbsp;% of New Year’s resolvers were still on track after six months, compared with 4&nbsp;% of people who wanted the same change but didn’t resolve to make it. Still, intending is only half the way: across many studies, roughly half of the people who intend to do something don’t follow through. Psychology calls this the <em>intention–behaviour gap</em>.</p>
    <p>The reasons are ordinary. The goal has no time, so the right moment passes. Something else is more appealing right then. The goal is too big to start today. And one missed day feels like the whole plan has failed.</p>
    {RES_CITE_1}

    <h2>Five things that help.</h2>
    <ol>
      <li><strong>Turn the goal into an action.</strong> “Get fit” isn’t something you can do on a Tuesday; “a 20-minute run” is. Phrase it as something to do, not something to stop: in an experiment with over 1,000 resolvers, goals to start something (“eat more vegetables”) succeeded more often than goals to avoid something (“no more sweets”), 59&nbsp;% against 47&nbsp;% after one year.</li>
      <li><strong>Give it a time and a place.</strong> “On Monday at 7:00, I put on my running shoes by the front door.” Plans like this, called <em>implementation intentions</em>, had a medium-to-large effect on reaching goals across almost a hundred studies.</li>
      <li><strong>Start small, and break big goals down.</strong> A first step you can take today beats a plan for the whole year.</li>
      <li><strong>Expect misses, and carry on.</strong> In a study on forming new habits, it took a median of 66 days until a behaviour felt automatic (between 18 and 254), and missing a single day barely set people back. A broken streak isn’t a broken plan.</li>
      <li><strong>You don’t need January.</strong> Fresh starts work on any landmark: a Monday, the first of the month, a birthday. If it didn’t work out, begin again at the next one.</li>
    </ol>
    {RES_CITE_2}
""",
 how=f'''
    <h2>How {V} does it.</h2>
    <p>{V} isn’t a habit tracker: no streaks, no charts. It works on the step where resolutions usually stall, and every morning gives them a time and a place in your day. Whether it helps you is an open question: {V} itself hasn’t been studied yet.</p>
    <ul>
      <li><strong>A resolution becomes a task.</strong> Add it as a recurring task: on a fixed schedule (daily, on weekdays, every Monday …) or a few days after you last did it.</li>
      <li><strong>Every morning, a time.</strong> While you plan your day, it’s suggested in a free gap between your appointments; you add it, move it or set it aside for today (see <a href="{{suggestions}}">planning your day from your to-do list</a>). Each planned block is a <i>Vorsatz</i>: an implementation intention, in your calendar.</li>
      <li><strong>The phone waits.</strong> Until the day is planned, the apps you chose pause. Emergency access is always there.</li>
      <li><strong>Big goals get small.</strong> “Learn Spanish” can start as a task that needs planning: first a 30-minute block to think it through, then it’s broken down into steps you can plan.</li>
      <li><strong>Misses are information.</strong> After each block, a short check-in asks Done, Partly or Not done; what’s not done goes back to the list. If a recurring task keeps slipping, {V} suggests an earlier start, more time or more space, with the reason and an Undo (see <a href="{{recurring}}">recurring tasks you keep putting off</a>).</li>
      <li><strong>When it becomes a habit</strong> and you keep doing it without a block, it’s suggested less often, so the plan makes room for what still needs it.</li>
    </ul>
''')
P[('de', 'resolutions')] = dict(
 title='Gute Vorsätze umsetzen: Warum Neujahrsvorsätze scheitern und was hilft',
 h1='Gute Vorsätze umsetzen: Warum Neujahrsvorsätze scheitern und was hilft.',
 desc='Neujahrsvorsätze und andere gute Vorsätze verlaufen oft im Sand – selten aus Mangel an Willenskraft. Was die Forschung über die Lücke zwischen Vorhaben und Tun weiß, fünf Dinge, die helfen, und wie die App Vorsatz deinen Vorsätzen Uhrzeit und Ort gibt.',
 lead='Mehr Sport, endlich den Papierkram erledigen, abends lesen statt scrollen: Am 1. Januar wirkt das alles machbar. Ein paar Wochen später ist der Alltag zurück, und von den Neujahrsvorsätzen ist nicht mehr viel übrig. Mit Charakterschwäche hat das wenig zu tun. Gute Vorsätze scheitern meist an derselben Stelle – zwischen Entscheiden und Tun.',
 strategy=f"""
    <h2>Warum gute Vorsätze verpuffen.</h2>
    <p>Sich etwas vorzunehmen, bringt durchaus etwas: In einer Studie hielten nach sechs Monaten noch 46&nbsp;% der Menschen mit Neujahrsvorsätzen durch – von denen, die dasselbe ändern wollten, sich aber nichts fest vorgenommen hatten, nur 4&nbsp;%. Trotzdem ist ein Vorsatz erst der halbe Weg: Studien zu ganz unterschiedlichen Vorhaben zeigen, dass etwa die Hälfte der Menschen ihre Absicht nicht in die Tat umsetzt. Die Psychologie spricht von der <em>Intentions-Verhaltens-Lücke</em>.</p>
    <p>Die Gründe sind ganz alltäglich: Für das Ziel gibt es keinen festen Zeitpunkt, also verstreicht der richtige Moment. Gerade ist etwas anderes verlockender. Das Ziel ist zu groß, um heute damit anzufangen. Und ein ausgelassener Tag fühlt sich an, als wäre gleich alles gescheitert.</p>
    {RES_CITE_1}

    <h2>Fünf Dinge, die helfen.</h2>
    <ol>
      <li><strong>Mach aus dem Ziel eine Handlung.</strong> „Fitter werden“ lässt sich an einem Dienstag nicht erledigen, „20 Minuten laufen“ schon. Formulier es als etwas, das du tun willst, nicht als etwas, das du lassen willst: In einem Experiment mit über 1.000 Neujahrsvorsätzen hatten Annäherungsziele („mehr Gemüse essen“) nach einem Jahr häufiger Erfolg als Vermeidungsziele („keine Süßigkeiten mehr“) – 59&nbsp;% gegenüber 47&nbsp;%.</li>
      <li><strong>Gib ihm eine Uhrzeit und einen Ort.</strong> „Montag um 7 Uhr ziehe ich an der Haustür die Laufschuhe an.“ Solche Pläne heißen <em>Durchführungsintentionen</em>. In einer Auswertung von fast hundert Studien halfen sie deutlich dabei, Ziele tatsächlich zu erreichen (ein mittlerer bis großer Effekt).</li>
      <li><strong>Fang klein an und teil große Ziele auf.</strong> Ein erster Schritt, den du heute schaffst, bringt mehr als ein Plan fürs ganze Jahr.</li>
      <li><strong>Rechne mit Aussetzern – und mach weiter.</strong> In einer Studie dauerte es im Mittel 66 Tage, bis eine neue Gewohnheit wie von selbst lief, je nach Person zwischen 18 und 254 Tagen. Einen Tag auszulassen, warf die Teilnehmenden dabei kaum zurück. Eine gerissene Serie ist kein gescheiterter Plan.</li>
      <li><strong>Es muss nicht Neujahr sein.</strong> Neuanfänge funktionieren an jedem Stichtag: an einem Montag, am Monatsersten, am Geburtstag. Lief es nicht, fang beim nächsten neu an.</li>
    </ol>
    {RES_CITE_2}
""",
 how=f'''
    <h2>Wie {V} das macht.</h2>
    <p>{V} ist kein Habit-Tracker: keine Serien, keine Statistiken. Es setzt dort an, wo Vorsätze meist hängen bleiben – jeden Morgen bekommen sie eine feste Zeit in deinem Tag. Ob dir das hilft, ist offen: {V} selbst wurde noch nicht wissenschaftlich untersucht.</p>
    <ul>
      <li><strong>Aus dem Vorsatz wird eine Aufgabe.</strong> Leg ihn als wiederkehrende Aufgabe an – in festem Rhythmus (täglich, werktags, jeden Montag …) oder immer ein paar Tage nach dem letzten Mal.</li>
      <li><strong>Jeden Morgen eine Uhrzeit.</strong> Wenn du morgens deinen Tag planst, schlägt {V} sie in einer Lücke zwischen deinen Terminen vor. Du trägst sie ein, verschiebst sie oder lässt sie für heute weg (siehe <a href="{{suggestions}}">den Tag aus der To-do-Liste planen</a>). Jeder geplante Block ist ein <i>Vorsatz</i> im Sinne der Psychologie: eine Durchführungsintention, direkt in deinem Kalender.</li>
      <li><strong>Das Handy wartet.</strong> Bis dein Tag geplant ist, pausieren die Apps, die du ausgewählt hast. Im Notfall kommst du jederzeit an sie heran.</li>
      <li><strong>Große Ziele werden klein.</strong> „Spanisch lernen“ legst du als Aufgabe an, die erst geplant werden muss: Zuerst gibt es einen 30-Minuten-Block zum Durchdenken, danach teilst du sie in Schritte auf, die sich einplanen lassen.</li>
      <li><strong>Aussetzer zeigen, was der Plan braucht.</strong> Nach jedem Block fragt {V} kurz nach: erledigt, teilweise oder nicht erledigt? Was offen bleibt, wandert zurück in die Liste. Rutscht eine wiederkehrende Aufgabe immer wieder nach hinten, schlägt {V} einen früheren Start, mehr Zeit oder größeren Abstand vor – mit Begründung und jederzeit rückgängig zu machen (siehe <a href="{{recurring}}">wiederkehrende Aufgaben, die liegen bleiben</a>).</li>
      <li><strong>Ist es zur Gewohnheit geworden</strong> und du erledigst es auch ohne Block, schlägt {V} es seltener vor. So bleibt im Plan Platz für das, was noch Unterstützung braucht.</li>
    </ul>
''')

# ------------------------------------------------------------------ mental load (D-131)
ML_CITE_1 = '<p class="cite">Daminger, A. (2019). The cognitive dimension of household labor. <i>American Sociological Review, 84</i>(4), 609–633. <a href="https://doi.org/10.1177/0003122419859007">doi:10.1177/0003122419859007</a> · Dean, L., Churchill, B., &amp; Ruppanner, L. (2022). The mental load: Building a deeper theoretical understanding of how cognitive and emotional labor over-load women and mothers. <i>Community, Work &amp; Family, 25</i>(1), 13–29. <a href="https://doi.org/10.1080/13668803.2021.2002813">doi:10.1080/13668803.2021.2002813</a></p>'
ML_CITE_2 = '<p class="cite">Reich-Stiebert, N., Froehlich, L., &amp; Voltmer, J.-B. (2023). Gendered mental labor: A systematic literature review on the cognitive dimension of unpaid work within the household and childcare. <i>Sex Roles, 88</i>(11–12), 475–494. <a href="https://doi.org/10.1007/s11199-023-01362-0">doi:10.1007/s11199-023-01362-0</a> · Weeks, A. C., Kowalewska, H., &amp; Ruppanner, L. (2025). Take a load off? Not for mothers: Gender, cognitive labor, and the limits of time and money. <i>Socius, 11</i>. <a href="https://doi.org/10.1177/23780231251384527">doi:10.1177/23780231251384527</a> · Daminger, A. (2020). De-gendered processes, gendered outcomes: How egalitarian couples make sense of non-egalitarian household practices. <i>American Sociological Review, 85</i>(5), 806–829. <a href="https://doi.org/10.1177/0003122420950208">doi:10.1177/0003122420950208</a> · Ahn, J. N., Haines, E. L., &amp; Mason, M. F. (2017). Gender stereotypes and the coordination of mnemonic work within heterosexual couples: Romantic partners manage their daily to-dos. <i>Sex Roles, 77</i>, 435–452. <a href="https://doi.org/10.1007/s11199-017-0743-1">doi:10.1007/s11199-017-0743-1</a> · Haupt, A., &amp; Gelbgiser, D. (2024). The gendered division of cognitive household labor, mental load, and family–work conflict in European countries. <i>European Societies, 26</i>(3), 828–854. <a href="https://doi.org/10.1080/14616696.2023.2271963">doi:10.1080/14616696.2023.2271963</a> · Ciciolla, L., &amp; Luthar, S. S. (2019). Invisible household labor and ramifications for adjustment: Mothers as captains of households. <i>Sex Roles, 81</i>(7–8), 467–486. <a href="https://doi.org/10.1007/s11199-018-1001-x">doi:10.1007/s11199-018-1001-x</a> · Coltrane, S. (1989). Household labor and the routine production of gender. <i>Social Problems, 36</i>(5), 473–490. <a href="https://doi.org/10.2307/3096813">doi:10.2307/3096813</a> · Taubin, D. Z., &amp; Maeir, A. (2024). “I wish it wasn’t all on me”: Women’s experiences living with a partner with ADHD. <i>Disability and Rehabilitation, 46</i>(14), 3017–3025. <a href="https://doi.org/10.1080/09638288.2023.2239158">doi:10.1080/09638288.2023.2239158</a></p>'
ML_CITE_3 = '<p class="cite">Masicampo, E. J., &amp; Baumeister, R. F. (2011). Consider it done! Plan making can eliminate the cognitive effects of unfulfilled goals. <i>Journal of Personality and Social Psychology, 101</i>(4), 667–683. <a href="https://doi.org/10.1037/a0024192">doi:10.1037/a0024192</a> · Gilbert, S. J., Boldt, A., Sachdeva, C., Scarampi, C., &amp; Tsai, P.-C. (2023). Outsourcing memory to external tools: A review of “intention offloading”. <i>Psychonomic Bulletin &amp; Review, 30</i>(1), 60–76. <a href="https://doi.org/10.3758/s13423-022-02139-4">doi:10.3758/s13423-022-02139-4</a> · Rode, J. A., &amp; Poole, E. S. (2018). Putting the gender back in digital housekeeping. <i>Proceedings of the 4th Conference on Gender &amp; IT</i>, 79–90. <a href="https://doi.org/10.1145/3196839.3196845">doi:10.1145/3196839.3196845</a></p>'

P[('en', 'mentalload')] = dict(
 title='Mental load: planning ahead so others don’t have to think for you',
 h1='Mental load: planning ahead, so the people around you don’t have to think for you.',
 desc='The mental load is the invisible work of thinking ahead, and it falls mostly on women. What research says about why, why “just tell me what to do” isn’t sharing, what actually helps, and what a planning app can and can’t do about it.',
 lead='Someone has to remember the dentist, the birthday present, the form that’s due on Friday. If planning ahead doesn’t come easily to you, that thinking doesn’t disappear. It moves to the people around you, and in most heterosexual couples, that means women. That invisible work has a name: the <em>mental load</em>.',
 strategy=f"""
    <h2>What the mental load is.</h2>
    <p>Housework is more than cooking and cleaning. In interviews with 35 couples, sociologist Allison Daminger found a separate, mostly invisible part she called <em>cognitive labour</em>: anticipating what will be needed, identifying the options, deciding, and keeping track until it’s done. Because this work is taxing but often invisible to both partners, it was a frequent source of conflict.</p>
    <p>A later review describes the mental load as cognitive and emotional work together, with three traits: it’s <strong>invisible</strong> (it happens in someone’s head), <strong>boundaryless</strong> (it follows you to work, into your free time and into the night) and <strong>enduring</strong> (it’s never finished).</p>
    {ML_CITE_1}

    <h2>Why it lands on women.</h2>
    <p>A systematic review of 31 studies comes to a clear result: women do the larger part of this thinking work, especially for children, and they bear more of its costs: stress, lower satisfaction with life and with the relationship, and setbacks at work. In Daminger’s couples, women did more of the anticipating and the keeping track; decisions were shared about equally. In ten European countries, a large share of the thinking work went along with more family–work conflict for women, but not for men.</p>
    <p>It isn’t a question of ability. The review traces it to expectations: in a series of studies, men were expected less to remind their partners of things, and relied more on their partners to remind them. And it sticks. In a survey of over 2,000 US parents, women’s jobs and earnings reduced their share of the physical housework, but not of the thinking work. Even couples who believe in equality tend to explain the imbalance away as the result of practical compromises, which keeps it in place.</p>
    <p>If planning ahead is hard for you because of ADHD, this can weigh even more: women living with a partner with ADHD described taking on so much of the organising that it felt like caring for him (“I wish it wasn’t all on me”). That isn’t a reason for shame, but it is a reason to find support for the planning that doesn’t come from your partner (see <a href="{{adhd}}">planning with ADHD</a>).</p>

    <h2>Helping isn’t sharing.</h2>
    <p>“Just tell me what to do” sounds generous. But whoever has to tell is still doing the anticipating, the deciding and the keeping track. Already in the 1980s, sociologist Scott Coltrane described this as a <em>manager–helper</em> pattern: the “helping” husbands waited to be told what to do, when and how. Sharing the mental load means taking over whole things, all four steps: noticing that the present is due, choosing it, buying it and making sure it arrives, without a reminder.</p>
    {ML_CITE_2}

    <h2>What helps.</h2>
    <ol>
      <li><strong>Take over whole areas, not single tasks.</strong> Birthdays, the car, the doctor’s appointments: from noticing to done. Agree on it out loud; unspoken, the load tends to slide back.</li>
      <li><strong>Make a plan, even before you can act.</strong> Unfinished goals keep coming back to mind. In a series of experiments, making a specific plan for them was enough to stop those intrusions and free up attention, before anything was done.</li>
      <li><strong>Look ahead yourself.</strong> Tomorrow, and the same day in one, two and four weeks: short enough to do daily, far enough to catch what needs preparing (see <a href="{{lookahead}}">a look-ahead against time blindness</a>).</li>
      <li><strong>Let a tool remind you, not a person.</strong> Calendars, lists and phone alerts are very effective at keeping intentions: a review of the research on “intention offloading” calls it highly effective. If your phone reminds you, nobody else has to.</li>
      <li><strong>Make the plan visible.</strong> If the people it affects can see it, they don’t have to keep track of it for you.</li>
      <li><strong>Leave room around big days.</strong> A trip, a move or a family event needs more than its own hours: time to get there, and often a lighter day before or after.</li>
    </ol>
    {ML_CITE_3}
""",
 how=f'''
    <h2>Could {V} help? What’s known, and what isn’t.</h2>
    <p>I built {V} partly for this reason: the people close to me wanted things planned further ahead than I managed on my own, and I needed something that would do the thinking ahead with me, every day. Whether it actually takes load off the people around you hasn’t been studied: not for {V}, and as far as I could find, not for any planning app. What the research does suggest:</p>
    <ul>
      <li><strong>It works on your own part of the thinking.</strong> The four steps of cognitive labour map onto the daily plan: the look-ahead is for <em>anticipating</em>, a prep task, a buffer or a lighter day for <em>identifying and deciding</em>, and the check-in after each block for <em>keeping track</em> of your own plans. Plan-making frees attention, and reminders from a tool are known to work.</li>
      <li><strong>It can’t move responsibility for you.</strong> Research on how the mental load “sticks” suggests that more time or better tools alone don’t shift it. That takes an agreement about who owns what. {V} can help you keep it.</li>
      <li><strong>It mustn’t become new work for someone else.</strong> Research on technology at home shows that looking after devices and apps is itself gendered work. If your partner ends up entering your tasks into {V}, nothing has changed. The tasks have to be yours: you notice them, you add them.</li>
    </ul>
    <p>{V} doesn’t divide chores between people or keep score of who does what. In practice:</p>
    <ul>
      <li><strong>A daily moment to plan.</strong> Every morning, before the apps that pull you away, {V} suggests tasks from your list in the free time between your appointments (see <a href="{{suggestions}}">planning your day from your to-do list</a>). Evening planning works too (see <a href="{{evening}}">plan tomorrow tonight</a>).</li>
      <li><strong>A look-ahead with something to do.</strong> Tomorrow and the same weekday in 1, 2 and 4 weeks. Next to each appointment: a prep task with that day as its deadline, a buffer before or after it in your calendar, or a lighter day before or after it, which starts with fewer suggestions.</li>
      <li><strong>Deadlines weigh by your real time.</strong> A task due Friday moves up when Wednesday and Thursday are full, and something added today for tomorrow moves up too.</li>
      <li><strong>Plans where others can see them.</strong> Planned blocks go into the calendar you choose. If that’s a calendar you share, the people around you see the plan without asking. {V} itself never shares anything.</li>
    </ul>
    <p>If you try it for this, I’d like to hear whether it changed anything at home, for you and for the people around you.</p>
''')
P[('de', 'mentalload')] = dict(
 title='Mental Load: vorausplanen, damit andere nicht für dich mitdenken müssen',
 h1='Mental Load: vorausplanen, damit die Menschen um dich herum nicht für dich mitdenken müssen.',
 desc='Mental Load ist die unsichtbare Arbeit des Vorausdenkens – und sie liegt meist bei Frauen. Was die Forschung über die Gründe weiß, warum „Sag mir einfach, was ich tun soll“ kein Teilen ist, was wirklich hilft und was eine Planungs-App dabei kann und was nicht.',
 lead='Irgendwer muss an den Zahnarzttermin denken, an das Geburtstagsgeschenk, an das Formular, das bis Freitag weg muss. Fällt dir das Vorausplanen schwer, verschwindet dieses Mitdenken nicht – es wandert zu den Menschen um dich herum. In den meisten heterosexuellen Paaren heißt das: zu Frauen. Für diese unsichtbare Arbeit gibt es einen Namen: <em>Mental Load</em>.',
 strategy=f"""
    <h2>Was Mental Load ist.</h2>
    <p>Hausarbeit ist mehr als Kochen und Putzen. In Interviews mit 35 Paaren stieß die Soziologin Allison Daminger auf einen eigenen, meist unsichtbaren Teil, den sie <em>kognitive Arbeit</em> nennt: vorhersehen, was gebraucht wird, Möglichkeiten finden, entscheiden – und dranbleiben, bis es erledigt ist. Weil diese Arbeit anstrengt, aber oft für beide unsichtbar bleibt, war sie ein häufiger Grund für Streit.</p>
    <p>Eine spätere Übersichtsarbeit beschreibt Mental Load als kognitive und emotionale Arbeit zugleich, mit drei Merkmalen: Er ist <strong>unsichtbar</strong> (er passiert im Kopf), <strong>grenzenlos</strong> (er geht mit zur Arbeit, in die Freizeit und in die Nacht) und <strong>dauerhaft</strong> (er ist nie fertig).</p>
    {ML_CITE_1}

    <h2>Warum er bei Frauen landet.</h2>
    <p>Eine systematische Übersicht über 31 Studien kommt zu einem klaren Ergebnis: Frauen leisten den größeren Teil dieser Denkarbeit, vor allem rund um Kinder – und sie tragen mehr von den Folgen: Stress, weniger Zufriedenheit mit dem Leben und mit der Beziehung, Nachteile im Beruf. Bei Damingers Paaren übernahmen Frauen mehr vom Vorhersehen und vom Im-Blick-Behalten; Entscheidungen trafen beide etwa gleich oft. In zehn europäischen Ländern ging ein großer Anteil an der Denkarbeit für Frauen mit mehr Konflikten zwischen Familie und Beruf einher – für Männer nicht.</p>
    <p>Mit Fähigkeiten hat das nichts zu tun. Die Übersicht führt es auf Erwartungen zurück: In einer Reihe von Studien wurde von Männern seltener erwartet, ihre Partnerin an etwas zu erinnern – und sie verließen sich öfter darauf, selbst erinnert zu werden. Und es hält sich hartnäckig: In einer Befragung von über 2.000 Eltern in den USA senkten Beruf und Einkommen von Frauen ihren Anteil an der körperlichen Hausarbeit, nicht aber an der Denkarbeit. Selbst Paare, die an Gleichberechtigung glauben, erklären die Schieflage gern als Ergebnis praktischer Kompromisse – und genau das hält sie aufrecht.</p>
    <p>Fällt dir das Vorausplanen wegen ADHS schwer, kann das noch schwerer wiegen: Frauen, die mit einem Partner mit ADHS leben, beschrieben, so viel vom Organisieren zu übernehmen, dass es sich wie Pflege anfühlte („Ich wünschte, es läge nicht alles bei mir“). Das ist kein Grund zur Scham – aber ein Grund, dir Unterstützung beim Planen zu suchen, die nicht von deiner Partnerin oder deinem Partner kommt (siehe <a href="{{adhd}}">Planen mit ADHS</a>).</p>

    <h2>Helfen ist nicht Teilen.</h2>
    <p>„Sag mir einfach, was ich tun soll“ klingt großzügig. Aber wer sagen muss, was zu tun ist, übernimmt weiterhin das Vorhersehen, das Entscheiden und das Im-Blick-Behalten. Schon in den 1980er-Jahren beschrieb der Soziologe Scott Coltrane dieses Muster als <em>Manager und Helfer</em>: Die „helfenden“ Ehemänner warteten darauf, gesagt zu bekommen, was, wann und wie. Mental Load zu teilen heißt, ganze Dinge zu übernehmen, mit allen vier Schritten: merken, dass das Geschenk fällig ist, es aussuchen, kaufen und dafür sorgen, dass es ankommt – ohne Erinnerung.</p>
    {ML_CITE_2}

    <h2>Was hilft.</h2>
    <ol>
      <li><strong>Übernimm ganze Bereiche, nicht einzelne Aufgaben.</strong> Geburtstage, das Auto, die Arzttermine: vom Merken bis zum Erledigen. Sprecht es laut aus – unausgesprochen rutscht die Last gern zurück.</li>
      <li><strong>Mach einen Plan, auch bevor du loslegen kannst.</strong> Unerledigtes kommt einem immer wieder in den Sinn. In einer Reihe von Experimenten reichte ein konkreter Plan dafür, damit diese Gedanken aufhörten und wieder Aufmerksamkeit frei wurde – bevor überhaupt etwas erledigt war.</li>
      <li><strong>Schau selbst voraus.</strong> Morgen und derselbe Tag in einer, zwei und vier Wochen: kurz genug für jeden Tag, weit genug, um zu sehen, was Vorbereitung braucht (siehe <a href="{{lookahead}}">Vorausschauen gegen Zeitblindheit</a>).</li>
      <li><strong>Lass dich von einem Werkzeug erinnern, nicht von einem Menschen.</strong> Kalender, Listen und Erinnerungen auf dem Handy helfen sehr zuverlässig, Vorhaben nicht zu vergessen – eine Übersicht zum „Auslagern von Absichten“ nennt das hoch wirksam. Erinnert dich dein Handy, muss es niemand sonst tun.</li>
      <li><strong>Mach den Plan sichtbar.</strong> Wenn die Menschen, die er betrifft, ihn sehen können, müssen sie ihn nicht für dich im Blick behalten.</li>
      <li><strong>Lass Luft um große Tage.</strong> Eine Reise, ein Umzug oder ein Familienfest braucht mehr als die eigenen Stunden: Zeit für den Weg, und oft einen leichteren Tag davor oder danach.</li>
    </ol>
    {ML_CITE_3}
""",
 how=f'''
    <h2>Kann {V} helfen? Was man weiß – und was nicht.</h2>
    <p>Ich habe {V} auch aus diesem Grund gebaut: Die Menschen, die mir nahestehen, wollten Dinge weiter im Voraus geplant haben, als ich es allein geschafft habe – und ich brauchte etwas, das jeden Tag mit mir vorausdenkt. Ob es den Menschen um dich herum tatsächlich etwas abnimmt, ist nicht untersucht: nicht für {V} und, soweit ich finden konnte, für keine Planungs-App. Was die Forschung nahelegt:</p>
    <ul>
      <li><strong>Es setzt bei deinem eigenen Teil des Denkens an.</strong> Die vier Schritte kognitiver Arbeit finden sich im Tagesplan wieder: Der Blick voraus ist fürs <em>Vorhersehen</em>, eine Vorbereitungsaufgabe, ein Puffer oder ein leichterer Tag fürs <em>Finden und Entscheiden</em>, und die kurze Nachfrage nach jedem Block fürs <em>Im-Blick-Behalten</em> deiner eigenen Pläne. Ein Plan macht den Kopf frei, und Erinnerungen von einem Werkzeug wirken nachweislich.</li>
      <li><strong>Verantwortung verschiebt es nicht für dich.</strong> Die Forschung dazu, wie hartnäckig Mental Load „kleben“ bleibt, legt nahe: Mehr Zeit oder bessere Werkzeuge allein ändern daran wenig. Dafür braucht es eine Absprache, wer wofür zuständig ist. {V} kann dir helfen, sie einzuhalten.</li>
      <li><strong>Es darf nicht zur neuen Arbeit für jemand anderen werden.</strong> Forschung zu Technik im Haushalt zeigt: Sich um Geräte und Apps zu kümmern, ist selbst geschlechtsspezifisch verteilte Arbeit. Trägt am Ende deine Partnerin oder dein Partner deine Aufgaben in {V} ein, hat sich nichts geändert. Die Aufgaben müssen deine sein: Du bemerkst sie, du legst sie an.</li>
    </ul>
    <p>{V} verteilt keine Aufgaben zwischen Menschen und zählt nicht, wer was macht. Im Alltag:</p>
    <ul>
      <li><strong>Ein fester Moment zum Planen.</strong> Jeden Morgen, bevor die Apps dich ablenken, schlägt {V} Aufgaben aus deiner Liste in der freien Zeit zwischen deinen Terminen vor (siehe <a href="{{suggestions}}">den Tag aus der To-do-Liste planen</a>). Abends geht es auch (siehe <a href="{{evening}}">morgen schon heute Abend planen</a>).</li>
      <li><strong>Ein Blick voraus, mit dem du etwas anfangen kannst.</strong> Morgen und derselbe Wochentag in 1, 2 und 4 Wochen. Neben jedem Termin: eine Vorbereitungsaufgabe mit diesem Tag als Frist, ein Puffer davor oder danach im Kalender oder ein leichterer Tag davor oder danach, der mit weniger Vorschlägen beginnt.</li>
      <li><strong>Fristen zählen nach deiner echten Zeit.</strong> Eine Aufgabe, die Freitag fällig ist, rückt nach vorn, wenn Mittwoch und Donnerstag voll sind – und was du heute für morgen anlegst, ebenfalls.</li>
      <li><strong>Pläne, die andere sehen können.</strong> Geplante Blöcke landen in dem Kalender, den du wählst. Teilst du ihn, sehen die Menschen um dich herum den Plan, ohne nachfragen zu müssen. {V} selbst teilt nie etwas.</li>
    </ul>
    <p>Wenn du es dafür ausprobierst, würde ich gern hören, ob sich zu Hause etwas verändert hat – für dich und für die Menschen um dich herum.</p>
''')

SUMMARY = {
 ('en', 'suggestions'): ['A to-do list says what, not when. A time and a place make starting far more likely.', 'Plan from real free time, pick by urgency, and give each task its own block.', 'If something doesn’t fit today, break it down or plan a shorter block.'],
 ('de', 'suggestions'): ['Eine To-do-Liste sagt, was – nicht, wann. Uhrzeit und Ort machen das Anfangen viel wahrscheinlicher.', 'Plane von echter freier Zeit aus, wähl nach Dringlichkeit und gib jeder Aufgabe einen eigenen Block.', 'Passt etwas heute nicht, teil es auf oder plan einen kürzeren Block.'],
 ('en', 'lookahead'): ['Time blindness: the future feels unreal until it’s here, so things sneak up on you.', 'Every day, glance at tomorrow and the same weekday in 1, 2 and 4 weeks.', 'Turn appointments into prep tasks early, and recall one date instead of rereading.'],
 ('de', 'lookahead'): ['Zeitblindheit: Die Zukunft fühlt sich erst echt an, wenn sie da ist – also überrascht sie dich.', 'Schau jeden Tag auf morgen und denselben Wochentag in 1, 2 und 4 Wochen.', 'Mach aus Terminen früh Vorbereitungsaufgaben und ruf ein Datum ab, statt es nachzulesen.'],
 ('en', 'estimates'): ['Underestimating time is normal. It even has a name: the planning fallacy.', 'After each task, note whether it took less time, about as long, or longer than planned.', 'Plan with your personal factor (the median), not with willpower.'],
 ('de', 'estimates'): ['Zeit zu unterschätzen ist normal. Es hat sogar einen Namen: Planungsfehlschluss.', 'Halt nach jeder Aufgabe fest, ob sie kürzer, wie geplant oder länger gedauert hat.', 'Plan mit deinem persönlichen Faktor (dem Median), nicht mit Willenskraft.'],
 ('en', 'recurring'): ['A recurring task that’s often late needs a different plan, not more willpower.', 'Start earlier, allow realistic time, or space it out.', 'Adjust after a few rounds, not after every one.'],
 ('de', 'recurring'): ['Eine wiederkehrende Aufgabe, die oft zu spät dran ist, braucht einen anderen Plan, nicht mehr Willenskraft.', 'Früher anfangen, realistische Zeit einplanen oder mehr Abstand lassen.', 'Nach ein paar Runden anpassen, nicht nach jeder.'],
 ('en', 'evening'): ['Plan tomorrow in the evening, and the morning starts with doing, not deciding.', 'Keep it to about five minutes, at a time that fits your rhythm.', 'One reminder at most; in the morning, just a quick check.'],
 ('en', 'resolutions'): ['Resolutions rarely fail for lack of willpower, but between deciding and doing.', 'Turn the goal into a small action with a time and a place, phrased as something to do.', 'Expect misses and carry on: any Monday is a fresh start.'],
 ('de', 'resolutions'): ['Neujahrsvorsätze scheitern selten an mangelnder Willenskraft, sondern am Schritt vom Entscheiden zum Tun.', 'Mach aus dem Ziel eine kleine Handlung mit Uhrzeit und Ort – formuliert als etwas, das du tust.', 'Rechne mit Aussetzern und mach weiter: Jeder Montag ist ein Neuanfang.'],
 ('en', 'mentalload'): ['The mental load is the invisible work of thinking ahead: noticing, deciding, keeping track. It falls mostly on women.', '“Just tell me what to do” isn’t sharing: sharing means taking over whole things, from noticing to done.', 'A daily plan with a look-ahead can carry your own part of the thinking. Whether it takes load off others hasn’t been studied.'],
 ('de', 'mentalload'): ['Mental Load ist die unsichtbare Arbeit des Vorausdenkens: merken, entscheiden, im Blick behalten. Sie liegt meist bei Frauen.', '„Sag mir einfach, was ich tun soll“ ist kein Teilen: Teilen heißt, ganze Dinge zu übernehmen – vom Merken bis zum Erledigen.', 'Ein täglicher Plan mit Blick voraus kann deinen eigenen Teil des Denkens tragen. Ob er anderen etwas abnimmt, ist nicht untersucht.'],
 ('de', 'evening'): ['Plan morgen schon am Abend, dann beginnt der Morgen mit Tun statt mit Entscheiden.', 'Halt es bei etwa fünf Minuten, zu einer Uhrzeit, die zu deinem Rhythmus passt.', 'Höchstens eine Erinnerung; am Morgen nur ein kurzer Abgleich.'],
}

# Material icons (Apache 2.0) as visual anchors in front of the section headings (D-100)
ICON = {
    'why': 'M9 21c0 .55.45 1 1 1h4c.55 0 1-.45 1-1v-1H9v1zm3-19C8.14 2 5 5.14 5 9c0 2.38 1.19 4.47 3 5.74V17c0 .55.45 1 1 1h6c.55 0 1-.45 1-1v-2.26c1.81-1.27 3-3.36 3-5.74 0-3.86-3.14-7-7-7z',
    'steps': 'M22 7h-9v2h9V7zm0 8h-9v2h9v-2zM5.54 11 2 7.46l1.41-1.41 2.12 2.12 4.24-4.24 1.41 1.41L5.54 11zm0 8L2 15.46l1.41-1.41 2.12 2.12 4.24-4.24 1.41 1.41L5.54 19z',
    'how': 'M17 1.01 7 1c-1.1 0-2 .9-2 2v18c0 1.1.9 2 2 2h10c1.1 0 2-.9 2-2V3c0-1.1-.9-1.99-2-1.99zM17 19H7V5h10v14z',
}
SHOT = {'suggestions': ('2-planning', {'en': 'Planning: the day’s calendar with an added block and suggestions from the task list', 'de': 'Planung: der Kalender des Tages mit einem eingetragenen Block und Vorschlägen aus der Aufgabenliste'}),
        'lookahead': ('3-look-ahead', {'en': 'Looking ahead: tomorrow, in 1 week and in 2 weeks, with a task due by then', 'de': 'Vorausschauen: morgen, in 1 Woche und in 2 Wochen, mit einer bis dahin fälligen Aufgabe'})}


def icon_h2(svg_path):
    return f'<h2 class="with-icon"><span class="icon" aria-hidden="true"><svg viewBox="0 0 24 24" width="24" height="24"><path fill="currentColor" d="{svg_path}"/></svg></span>'


def enhance(lang, topic, strategy, how, root):
    """Sources fold out under their section; icons in front of the headings; a screenshot where one shows it."""
    src = 'Sources.' if lang == 'en' else 'Quellen.'
    strategy = re.sub(r'<p class="cite">(.*?)</p>', lambda m: f'<details class="sources"><summary>{src}</summary><p class="cite">{m.group(1)}</p></details>', strategy, flags=re.S)
    kinds = iter(['why', 'steps'])
    # the heading text gets its own span, so a flex heading keeps "How <i>Vorsatz</i> does it." on one line
    strategy = re.sub(r'<h2>(.*?)</h2>', lambda m: icon_h2(ICON[next(kinds, 'steps')]) + f'<span>{m.group(1)}</span></h2>', strategy)
    how = re.sub(r'<h2>(.*?)</h2>', lambda m: icon_h2(ICON['how']) + f'<span>{m.group(1)}</span></h2>', how, count=1)
    # these pages are landing pages: say in one sentence what Vorsatz is before describing it (D-100)
    home = root + ('de/' if lang == 'de' else '')
    intro = (f'    <p class="about-app"><a href="{home}"><i>Vorsatz</i></a> is a free, open-source daily planner for Android. Every morning, it helps you turn your to-do list into a plan for the day, and until that plan exists, it pauses the apps that would pull you away.</p>\n'
             if lang == 'en' else
             f'    <p class="about-app"><a href="{home}"><i>Vorsatz</i></a> ist ein kostenloser Open-Source-Tagesplaner für Android. Die App hilft dir jeden Morgen, aus deiner To-do-Liste einen Plan für den Tag zu machen – und bis er steht, pausiert sie die Apps, die dich sonst wegziehen.</p>\n')
    shot = ''
    if topic in SHOT:
        name, alt = SHOT[topic]
        img = f'{root}screenshots/{name}{"-de" if lang == "de" else ""}.png'
        shot = f'    <figure class="shot"><img src="{img}" width="360" height="808" loading="lazy" alt="{alt[lang]}"></figure>\n'
    how = re.sub(r'</h2>\n', lambda m: m.group(0) + intro + shot, how, count=1)
    return strategy, how


L = {
 'en': dict(home='Home', other='Deutsch', dl='Download for Android', more='More planning strategies.',
            cta_h='Try it tomorrow morning.', cta_p=f'{V} is a free daily planner for Android: no subscription, no ads, open source, no account, no tracking. For Android 10 and newer.',
            note=f'Something unclear, or does {V} behave differently from what’s described here? Tell me by <a href="mailto:kirill.kronhardt@tu-dortmund.de">email</a> or on <a href="https://github.com/kirkron/vorsatz-app/issues">GitHub</a>.',
            footer='<p><i>Vorsatz</i> is a private, non-commercial project by Kirill Kronhardt and not a service of TU Dortmund University. <a href="{home}">Home</a> · <a href="{dehome}#impressum" hreflang="de">Impressum</a> · Code: Apache License 2.0 · Texts: CC BY 4.0</p>'),
 'de': dict(home='Startseite', other='English', dl='Für Android herunterladen', more='Weitere Planungsstrategien.',
            cta_h='Probier’s morgen früh aus.', cta_p=f'{V} ist ein kostenloser Tagesplaner für Android: ohne Abo, ohne Werbung, Open Source, ohne Konto, ohne Tracking. Für Android 10 und neuer.',
            note=f'Ist etwas unklar, oder verhält sich {V} anders als hier beschrieben? Schreib mir per <a href="mailto:kirill.kronhardt@tu-dortmund.de">E-Mail</a> oder auf <a href="https://github.com/kirkron/vorsatz-app/issues">GitHub</a>.',
            footer='<p><i>Vorsatz</i> ist ein privates, nicht-kommerzielles Projekt von Kirill Kronhardt und kein Angebot der TU Dortmund. <a href="{dehome}">Startseite</a> · <a href="{dehome}#impressum">Impressum</a> · <a href="{dehome}#datenschutz">Datenschutz</a> · Code: Apache License 2.0 · Texte: CC BY 4.0</p>'),
}


def rel(frm, to):
    return '../' * frm.count('/') + to


def strip_tags(s):
    return re.sub(r'<[^>]+>', '', s)


def page(lang, topic):
    p = P[(lang, topic)]
    t = L[lang]
    path = SLUG[lang][topic]
    other = 'de' if lang == 'en' else 'en'
    root = rel(path, '')
    home = rel(path, '' if lang == 'en' else 'de/')
    links = {k: rel(path, SLUG[lang][k]) for k in TOPICS}
    links['adhd'] = rel(path, 'adhd/' if lang == 'en' else 'de/adhs/')     # hand-written page, not an explainer
    fill = lambda s: re.sub(r'\{(\w+)\}', lambda m: links.get(m.group(1), m.group(0)), s)
    strategy, how = enhance(lang, topic, fill(p['strategy']), fill(p['how']), root)
    short = 'In short.' if lang == 'en' else 'Kurz gesagt.'
    summary = '\n'.join(f'        <li>{x}</li>' for x in SUMMARY[(lang, topic)])
    nav = '\n'.join(f'      <li><a href="{links[k]}">{NAV[lang][k]}</a></li>' for k in TOPICS if k != topic)
    title = f'{p["title"]} – Vorsatz'
    en_url, de_url = SITE + SLUG['en'][topic], SITE + SLUG['de'][topic]
    ld = ('{"@context": "https://schema.org", "@type": "Article", "headline": "%s", "description": "%s", "inLanguage": "%s", '
          '"url": "%s", "author": {"@type": "Person", "name": "Kirill Kronhardt"}, "about": {"@type": "SoftwareApplication", "name": "Vorsatz", '
          '"operatingSystem": "Android", "applicationCategory": "ProductivityApplication", "url": "%s"}}') % (
        strip_tags(p['h1']).replace('"', '\\"'), p['desc'].replace('"', '\\"'), lang, SITE + path, SITE)
    return f'''<!doctype html>
<html lang="{lang}">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <!-- GENERATED by tools/site/make-explainers.py (D-98, D-100). Edit the generator, not this file. -->
  <title>{title}</title>
  <meta name="description" content="{p['desc']}">
  <link rel="canonical" href="{SITE + path}">
  <link rel="alternate" hreflang="en" href="{en_url}">
  <link rel="alternate" hreflang="de" href="{de_url}">
  <link rel="alternate" hreflang="x-default" href="{en_url}">
  <link rel="icon" href="{root}assets/mark.svg" type="image/svg+xml">
  <link rel="icon" href="{root}assets/icon-192.png" sizes="192x192" type="image/png">
  <link rel="apple-touch-icon" href="{root}assets/apple-touch-icon.png">
  <meta name="theme-color" content="#6A40A5">
  <meta property="og:type" content="article">
  <meta property="og:site_name" content="Vorsatz">
  <meta property="og:title" content="{title}">
  <meta property="og:description" content="{p['desc']}">
  <meta property="og:url" content="{SITE + path}">
  <meta property="og:image" content="{SITE}assets/social-preview{'-de' if lang == 'de' else ''}.jpg">
  <meta property="og:image:width" content="1280">
  <meta property="og:image:height" content="640">
  <meta property="og:image:type" content="image/jpeg">
  <meta name="twitter:card" content="summary_large_image">
  <script type="application/ld+json">{ld}</script>
  <link rel="stylesheet" href="{root}assets/site.css?v={CSSV}">
</head>
<body>
<div class="wrap narrow">
  <header class="top with-brand">
    <a class="brandbar" href="{home}"><img src="{root}assets/mark.svg" alt="" width="40" height="40"><span>Vorsatz</span></a>
    <nav><a href="{rel(path, SLUG[other][topic])}" hreflang="{other}" lang="{other}">{t['other']}</a><a href="https://github.com/kirkron/vorsatz-app">GitHub</a></nav>
  </header>

  <main class="explainer">
    <h1>{p['h1']}</h1>
    <p class="lead">{p['lead']}</p>
    <section class="in-short" aria-labelledby="in-short">
      <h2 id="in-short">{short}</h2>
      <ul>
{summary}
      </ul>
    </section>
{strategy}
{how}
    <p class="note">{t['note']}</p>

    <section class="cta-band">
      <h2>{t['cta_h']}</h2>
      <p>{t['cta_p']}</p>
      <a class="btn primary" href="https://github.com/kirkron/vorsatz-app/releases/latest">{t['dl']}</a>
    </section>

    <h2>{t['more']}</h2>
    <ul class="more-links">
{nav}
    </ul>
  </main>

  <footer>
    {t['footer'].format(home=home, dehome=rel(path, 'de/'))}
  </footer>
</div>
</body>
</html>
'''


for lang in ('en', 'de'):
    for topic in TOPICS:
        out = 'docs/' + SLUG[lang][topic] + 'index.html'
        os.makedirs(os.path.dirname(out), exist_ok=True)
        open(out, 'w', encoding='utf-8').write(page(lang, topic))
        print('wrote', out)
