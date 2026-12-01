"""The website's "how it works" explainer pages, EN and DE (D-98). Run from the repo root: python tools/site/make-explainers.py ."""
import sys, os
os.chdir(sys.argv[1])
SITE = 'https://kirkron.github.io/vorsatz-app/'
CSSV = None
import re
CSSV = re.search(r'site\.css\?v=(\d+)', open('docs/index.html', encoding='utf-8').read()).group(1)
V = '<i>Vorsatz</i>'

TOPICS = ['suggestions', 'estimates', 'recurring', 'evening']
SLUG = {
    'en': {'suggestions': 'how-it-works/suggestions/', 'estimates': 'how-it-works/time-estimates/',
           'recurring': 'how-it-works/recurring-tasks/', 'evening': 'how-it-works/evening-reminder/'},
    'de': {'suggestions': 'de/so-funktionierts/vorschlaege/', 'estimates': 'de/so-funktionierts/zeitschaetzungen/',
           'recurring': 'de/so-funktionierts/wiederkehrende-aufgaben/', 'evening': 'de/so-funktionierts/abenderinnerung/'},
}
NAV = {
    'en': {'suggestions': 'How suggestions are chosen', 'estimates': 'How time estimates learn',
           'recurring': 'How recurring tasks adapt', 'evening': 'How the evening reminder finds its time'},
    'de': {'suggestions': 'Wie Vorschläge entstehen', 'estimates': 'Wie Zeitschätzungen lernen',
           'recurring': 'Wie sich wiederkehrende Aufgaben anpassen', 'evening': 'Wie die Abenderinnerung ihre Uhrzeit findet'},
}

PAGES = {
 ('en', 'suggestions'): dict(
  title='How suggestions are chosen',
  desc='How Vorsatz, a free daily planner for Android, picks tasks for your morning, ranks them, places them into free time in your calendar, and tells you what doesn’t fit today.',
  pitch=f'Every morning, {V} suggests a few tasks from your list and places them into free time in your calendar. Nothing goes into your calendar until you add it. Here’s exactly how the suggestions come about, with no black box and no AI.',
  body=f'''
    <h2>Which tasks are considered.</h2>
    <ul>
      <li>Open tasks from your list, including ones with a deadline.</li>
      <li>Recurring tasks from a few days before they’re due (their <em>lead time</em>), so there’s room to fit them in.</li>
      <li>Tasks marked “needs planning” become a 30-minute block “Plan: …” first, to break them into steps.</li>
      <li>Not included: tasks that already have a block today, and tasks whose smaller steps are still open (the steps are suggested instead).</li>
    </ul>

    <h2>How they’re ranked.</h2>
    <p>Each task gets points. The highest scores are suggested first:</p>
    <table>
      <thead><tr><th>What</th><th>Points</th></tr></thead>
      <tbody>
        <tr><td>Deadline today or already passed</td><td>+100</td></tr>
        <tr><td>Deadline coming up: the more work per remaining day, the more points</td><td>+20 to +90</td></tr>
        <tr><td>Recurring task due today</td><td>+50, plus 10 for each day it’s overdue</td></tr>
        <tr><td>Recurring task within its lead time</td><td>+20</td></tr>
        <tr><td>Age: tasks that have waited longer</td><td>+0.5 per day, at most 30 days</td></tr>
        <tr><td>Each time you set it aside with “Not today”</td><td>−15</td></tr>
      </tbody>
    </table>
    <p>For the deadline points, a task that still needs planning counts as about two hours of work. The rules are deliberately simple and the same for everyone, so you can always see why something comes up.</p>

    <h2>How long each block is.</h2>
    <p>Your estimate, rounded up to 5 minutes. Without an estimate, a task gets 30 minutes. If you’ve accepted a learned calibration factor (see <a href="{{estimates}}">how time estimates learn</a>), estimates are multiplied by it first.</p>

    <h2>Where they go.</h2>
    <p>{V} looks at all calendars you’ve switched on and keeps 5 minutes of breathing room around every appointment. Gaps shorter than 15 minutes don’t count. Then it goes through the ranked list and puts each task into the earliest gap where it fits, between 8:00 and 22:00, four suggestions at a time. Want more? “Suggestion” adds the next one.</p>
    <p>You decide: add a suggestion, move it, make it longer or shorter, or set it aside for today. Only what you add ends up in your calendar.</p>

    <h2>What doesn’t fit today.</h2>
    <p>If a task is longer than any free time left today, it’s listed under “Doesn’t fit today”, with its length, so it never just goes missing. Tap it to break it into smaller steps or to plan a shorter block anyway, as long as the longest free time allows.</p>
''',
  why=f'<p class="why"><strong>Why suggestions instead of an empty page:</strong> deciding what to do, and when, is the step where good intentions most often get stuck. A ready-made proposal turns that decision into a quick yes or no, and a block with a time and a place is an if-then plan, which makes it considerably more likely to happen.</p>\n    <p class="cite">Gollwitzer, P. M., &amp; Sheeran, P. (2006). Implementation intentions and goal achievement: A meta-analysis of effects and processes. <i>Advances in Experimental Social Psychology, 38</i>, 69–119.</p>'),

 ('de', 'suggestions'): dict(
  title='Wie Vorschläge entstehen',
  desc='Wie Vorsatz, ein kostenloser Tagesplaner für Android, Aufgaben für deinen Morgen auswählt, sortiert, in freie Zeit im Kalender legt und dir sagt, was heute nicht passt.',
  pitch=f'Jeden Morgen schlägt dir {V} ein paar Aufgaben aus deiner Liste vor und legt sie in freie Zeit in deinem Kalender. In den Kalender kommt nur, was du selbst einträgst. So entstehen die Vorschläge genau – ohne Blackbox und ohne KI.',
  body=f'''
    <h2>Welche Aufgaben infrage kommen.</h2>
    <ul>
      <li>Offene Aufgaben aus deiner Liste, auch solche mit Frist.</li>
      <li>Wiederkehrende Aufgaben schon ein paar Tage, bevor sie fällig sind (ihre <em>Vorlaufzeit</em>), damit Platz bleibt, sie unterzubringen.</li>
      <li>Aufgaben, die erst geplant werden müssen, kommen zuerst als 30-Minuten-Block „Planen: …“, um sie in Schritte zu teilen.</li>
      <li>Nicht dabei: Aufgaben, die heute schon einen Block haben, und Aufgaben, deren kleinere Schritte noch offen sind (dann kommen die Schritte).</li>
    </ul>

    <h2>Wie sie sortiert werden.</h2>
    <p>Jede Aufgabe bekommt Punkte. Die mit den meisten kommen zuerst:</p>
    <table>
      <thead><tr><th>Was</th><th>Punkte</th></tr></thead>
      <tbody>
        <tr><td>Frist heute oder schon vorbei</td><td>+100</td></tr>
        <tr><td>Frist naht: je mehr Arbeit pro verbleibendem Tag, desto mehr Punkte</td><td>+20 bis +90</td></tr>
        <tr><td>Wiederkehrende Aufgabe heute fällig</td><td>+50, plus 10 für jeden Tag Verzug</td></tr>
        <tr><td>Wiederkehrende Aufgabe in ihrer Vorlaufzeit</td><td>+20</td></tr>
        <tr><td>Alter: Aufgaben, die schon länger warten</td><td>+0,5 pro Tag, höchstens 30 Tage</td></tr>
        <tr><td>Jedes Mal „Nicht heute“</td><td>−15</td></tr>
      </tbody>
    </table>
    <p>Für die Fristpunkte zählt eine Aufgabe, die noch geplant werden muss, als etwa zwei Stunden Arbeit. Die Regeln sind bewusst einfach und für alle gleich – so siehst du immer, warum etwas auftaucht.</p>

    <h2>Wie lang ein Block wird.</h2>
    <p>Deine Schätzung, aufgerundet auf 5 Minuten. Ohne Schätzung bekommt eine Aufgabe 30 Minuten. Hast du einen gelernten Korrekturfaktor angenommen (siehe <a href="{{estimates}}">wie Zeitschätzungen lernen</a>), wird die Schätzung vorher damit multipliziert.</p>

    <h2>Wohin sie kommen.</h2>
    <p>{V} schaut in alle Kalender, die du eingeschaltet hast, und lässt um jeden Termin 5 Minuten Luft. Lücken unter 15 Minuten zählen nicht. Dann geht es die sortierte Liste durch und legt jede Aufgabe in die früheste Lücke, in die sie passt – zwischen 8 und 22 Uhr, vier Vorschläge auf einmal. Mehr gefällig? „Vorschlag“ holt den nächsten.</p>
    <p>Du entscheidest: Vorschlag eintragen, verschieben, länger oder kürzer machen oder für heute zurücklegen. In deinen Kalender kommt nur, was du einträgst.</p>

    <h2>Was heute nicht passt.</h2>
    <p>Ist eine Aufgabe länger als jede freie Zeit, die heute noch bleibt, steht sie mit ihrer Dauer unter „Passt heute nicht“ – so geht nichts einfach verloren. Tipp darauf, um sie in kleinere Schritte zu teilen oder trotzdem einen kürzeren Block einzuplanen, so lang die längste freie Zeit es erlaubt.</p>
''',
  why=f'<p class="why"><strong>Warum Vorschläge statt einer leeren Seite:</strong> Zu entscheiden, was du wann machst, ist der Schritt, an dem gute Vorsätze am häufigsten hängen bleiben. Ein fertiger Vorschlag macht daraus ein schnelles Ja oder Nein, und ein Block mit Uhrzeit und Ort ist ein Wenn-dann-Plan – der wird deutlich wahrscheinlicher umgesetzt.</p>\n    <p class="cite">Gollwitzer, P. M., &amp; Sheeran, P. (2006). Implementation intentions and goal achievement: A meta-analysis of effects and processes. <i>Advances in Experimental Social Psychology, 38</i>, 69–119.</p>'),

 ('en', 'estimates'): dict(
  title='How time estimates learn',
  desc='How Vorsatz learns how long your tasks really take: short check-ins after each block, a learned factor that is only ever offered, never applied silently, and stays on your phone.',
  pitch=f'Most of us think things take less time than they do. {V} doesn’t tell you to estimate better. It quietly notices how your plans and your days compare, and once it has enough to go on, it offers to plan with a bit more time. You decide.',
  body=f'''
    <h2>A short check-in after each block.</h2>
    <p>When a planned block ends, a silent notification asks how it went: <strong>Done</strong>, <strong>Partly</strong> or <strong>Not done</strong>. After Done or Partly, the same notification asks one more thing: compared to the plan, was it <strong>Shorter</strong>, <strong>About right</strong> or <strong>Longer</strong>? Both answers are optional. Unanswered check-ins disappear after 12 hours and show up again the next morning on the “Yesterday” screen, where you can also change an answer.</p>

    <h2>What gets recorded.</h2>
    <p>No stopwatch, just a rough idea: “shorter” counts as about three quarters of the block, “about right” as the block, and “longer” as about one and a half times the block. If you skip the question, the block counts as planned.</p>

    <h2>When it offers a change.</h2>
    <ul>
      <li>After at least 10 answers (Done or Partly, for tasks with an estimate), {V} takes the <em>median</em> ratio of time taken to time estimated. The median isn’t thrown off by one unusual day.</li>
      <li>If that differs from what’s used now by at least 10 %, the Today screen offers it, for example: “your 30 minutes tend to be 40”.</li>
      <li>Only if you accept, suggestions plan with that factor from then on. If you say no, it asks again only after 10 more answers.</li>
      <li>You can reset it any time under Settings → Planning.</li>
    </ul>
    <p>It never changes your estimates behind your back, and none of this leaves your phone.</p>

    <h2>Recurring tasks learn on their own.</h2>
    <p>For tasks that come back regularly, the same answers also adjust that one task’s length. See <a href="{{recurring}}">how recurring tasks adapt</a>.</p>
''',
  why=f'<p class="why"><strong>Why:</strong> Underestimating how long things take is so common it has a name, the planning fallacy, and part of it comes from remembering past durations as shorter than they were. Feedback on your own actual times is what corrects it: the learned factor turns a vague “I’m always late” into a concrete, kind adjustment.</p>\n    <p class="cite">Buehler, R., Griffin, D., &amp; Ross, M. (1994). Exploring the “planning fallacy”: Why people underestimate their task completion times. <i>Journal of Personality and Social Psychology, 67</i>(3), 366–381. · Roy, M. M., Christenfeld, N. J. S., &amp; McKenzie, C. R. M. (2005). Underestimating the duration of future events: Memory incorrectly used or memory bias? <i>Psychological Bulletin, 131</i>(5), 738–756.</p>'),

 ('de', 'estimates'): dict(
  title='Wie Zeitschätzungen lernen',
  desc='Wie Vorsatz lernt, wie lange deine Aufgaben wirklich dauern: kurze Rückfragen nach jedem Block, ein gelernter Faktor, der nur angeboten und nie heimlich angewendet wird – und alles bleibt auf deinem Handy.',
  pitch=f'Die meisten von uns halten Dinge für schneller erledigt, als sie es sind. {V} verlangt nicht, dass du besser schätzt. Es merkt sich nebenbei, wie Plan und Tag zusammenpassen, und bietet dir an, mit etwas mehr Zeit zu planen, sobald es genug weiß. Du entscheidest.',
  body=f'''
    <h2>Eine kurze Rückfrage nach jedem Block.</h2>
    <p>Wenn ein geplanter Block endet, fragt eine lautlose Benachrichtigung, wie es lief: <strong>Erledigt</strong>, <strong>Teilweise</strong> oder <strong>Nicht erledigt</strong>. Nach Erledigt oder Teilweise fragt dieselbe Benachrichtigung noch eins: Im Vergleich zum Plan – <strong>Kürzer</strong>, <strong>Wie geplant</strong> oder <strong>Länger</strong>? Beide Antworten sind freiwillig. Unbeantwortete Rückfragen verschwinden nach 12 Stunden und tauchen am nächsten Morgen auf dem Bildschirm „Gestern“ wieder auf, wo du eine Antwort auch ändern kannst.</p>

    <h2>Was festgehalten wird.</h2>
    <p>Keine Stoppuhr, nur eine grobe Einordnung: „Kürzer“ zählt als etwa drei Viertel des Blocks, „Wie geplant“ als der Block und „Länger“ als etwa das Anderthalbfache. Lässt du die Frage aus, zählt der Block wie geplant.</p>

    <h2>Wann es eine Änderung anbietet.</h2>
    <ul>
      <li>Nach mindestens 10 Antworten (Erledigt oder Teilweise, bei Aufgaben mit Schätzung) bildet {V} den <em>Median</em> aus gebrauchter zu geschätzter Zeit. Den bringt ein einzelner ungewöhnlicher Tag nicht durcheinander.</li>
      <li>Weicht er um mindestens 10 % von dem ab, was gerade gilt, bietet der Heute-Bildschirm ihn an, etwa: „Deine 30 Minuten werden meist 40“.</li>
      <li>Nur wenn du zustimmst, planen Vorschläge ab dann mit diesem Faktor. Sagst du Nein, fragt es erst nach 10 weiteren Antworten wieder.</li>
      <li>Zurücksetzen kannst du ihn jederzeit unter Einstellungen → Planung.</li>
    </ul>
    <p>Es ändert deine Schätzungen nie hinter deinem Rücken, und nichts davon verlässt dein Handy.</p>

    <h2>Wiederkehrende Aufgaben lernen von selbst.</h2>
    <p>Bei Aufgaben, die regelmäßig wiederkommen, passen dieselben Antworten auch die Dauer genau dieser Aufgabe an. Siehe <a href="{{recurring}}">wie sich wiederkehrende Aufgaben anpassen</a>.</p>
''',
  why=f'<p class="why"><strong>Warum:</strong> Dass man unterschätzt, wie lange etwas dauert, ist so verbreitet, dass es einen Namen hat – den Planungsfehlschluss (<i lang="en">planning fallacy</i>). Ein Teil davon kommt daher, dass wir frühere Dauern kürzer in Erinnerung haben, als sie waren. Rückmeldung über die eigenen tatsächlichen Zeiten korrigiert das: Aus einem vagen „Ich bin immer zu spät“ wird eine konkrete, freundliche Anpassung.</p>\n    <p class="cite">Buehler, R., Griffin, D., &amp; Ross, M. (1994). Exploring the “planning fallacy”: Why people underestimate their task completion times. <i>Journal of Personality and Social Psychology, 67</i>(3), 366–381. · Roy, M. M., Christenfeld, N. J. S., &amp; McKenzie, C. R. M. (2005). Underestimating the duration of future events: Memory incorrectly used or memory bias? <i>Psychological Bulletin, 131</i>(5), 738–756.</p>'),

 ('en', 'recurring'): dict(
  title='How recurring tasks adapt',
  desc='How recurring tasks in Vorsatz adjust their length, lead time and interval to how they actually go, automatically, with a note and Undo, and never by shortening anything behind your back.',
  pitch=f'Watering the plants, the weekly shop, the tax folder: recurring tasks rarely go exactly as planned. Instead of reminding you that you’re late again, {V} adjusts the task to how it actually goes, and tells you what it changed and why.',
  body=f'''
    <h2>Two kinds of repeating.</h2>
    <ul>
      <li><strong>On a fixed schedule</strong>, for example every Monday.</li>
      <li><strong>After completion</strong>, for example 3 days after you last did it. The next date counts from when you actually finished.</li>
    </ul>
    <p>A recurring task shows up in your suggestions a few days before it’s due, its <em>lead time</em>, so there’s room to fit it in.</p>

    <h2>What it learns from.</h2>
    <p>Each time you complete a recurring task, {V} notes how many days late it was, how long it was planned for, and, if you answered the check-in, how long it took (<a href="{{estimates}}">“Shorter / About right / Longer”</a>). After at least 3 completions since the last change, it checks:</p>
    <table>
      <thead><tr><th>If …</th><th>then …</th><th>at most</th></tr></thead>
      <tbody>
        <tr><td>it took longer than planned (by more than 10 %) in 2 of the last 3 times</td><td>the estimate grows by a quarter, rounded up to 5 minutes</td><td>twice your original estimate</td></tr>
        <tr><td>it was done a day or more late in 3 of the last 4 times</td><td>it’s suggested one day earlier (lead time +1 day)</td><td>one day less than the interval (6 days on fixed schedules)</td></tr>
        <tr><td>it’s still late although the lead time is at its limit</td><td>the interval grows by a day (only “after completion” tasks)</td><td>twice your original interval</td></tr>
        <tr><td>it was on time the last 4 times</td><td>the lead time shrinks by a day</td><td>0 days</td></tr>
      </tbody>
    </table>

    <h2>What you keep in hand.</h2>
    <ul>
      <li>Every change comes with a short note that says why (“because it took longer 2 of the last 3 times”) and an <strong>Undo</strong>. The task’s summary screen also shows it.</li>
      <li>Estimates and intervals are never shortened automatically.</li>
      <li>After each change, counting starts over, so it doesn’t adjust every time.</li>
      <li>If you change the estimate or interval yourself, that becomes the new starting point.</li>
    </ul>
''',
  why=f'<p class="why"><strong>Why:</strong> Being late with a recurring task usually means it needs more time or an earlier start, not more willpower. Adjusting the plan to reality keeps it achievable, and achievable plans are the ones that keep you motivated. Lateness is read as information, never as failure.</p>\n    <p class="cite">Ryan, R. M., &amp; Deci, E. L. (2000). Self-determination theory and the facilitation of intrinsic motivation, social development, and well-being. <i>American Psychologist, 55</i>(1), 68–78.</p>'),

 ('de', 'recurring'): dict(
  title='Wie sich wiederkehrende Aufgaben anpassen',
  desc='Wie sich wiederkehrende Aufgaben in Vorsatz an den echten Verlauf anpassen – Dauer, Vorlaufzeit und Abstand, automatisch, mit Hinweis und Rückgängig, und nie mit heimlichem Kürzen.',
  pitch=f'Pflanzen gießen, Wocheneinkauf, Steuerordner: Wiederkehrende Aufgaben laufen selten genau nach Plan. Statt dich daran zu erinnern, dass du schon wieder spät dran bist, passt {V} die Aufgabe an den echten Verlauf an – und sagt dir, was es geändert hat und warum.',
  body=f'''
    <h2>Zwei Arten, sich zu wiederholen.</h2>
    <ul>
      <li><strong>Nach festem Rhythmus</strong>, etwa jeden Montag.</li>
      <li><strong>Nach Erledigung</strong>, etwa 3 Tage nach dem letzten Mal. Der nächste Termin zählt ab dem Tag, an dem du wirklich fertig warst.</li>
    </ul>
    <p>Eine wiederkehrende Aufgabe taucht schon ein paar Tage vor ihrer Fälligkeit in den Vorschlägen auf – ihre <em>Vorlaufzeit</em> –, damit Platz bleibt, sie unterzubringen.</p>

    <h2>Woraus sie lernt.</h2>
    <p>Jedes Mal, wenn du eine wiederkehrende Aufgabe erledigst, merkt sich {V}, wie viele Tage zu spät das war, wie lange sie geplant war und – falls du die Rückfrage beantwortet hast – wie lange sie gedauert hat (<a href="{{estimates}}">„Kürzer / Wie geplant / Länger“</a>). Nach mindestens 3 Erledigungen seit der letzten Änderung prüft es:</p>
    <table>
      <thead><tr><th>Wenn …</th><th>dann …</th><th>höchstens</th></tr></thead>
      <tbody>
        <tr><td>sie 2 der letzten 3 Male länger als geplant gedauert hat (um mehr als 10 %)</td><td>wächst die Schätzung um ein Viertel, aufgerundet auf 5 Minuten</td><td>das Doppelte deiner ursprünglichen Schätzung</td></tr>
        <tr><td>sie 3 der letzten 4 Male einen Tag oder mehr zu spät erledigt wurde</td><td>wird sie einen Tag früher vorgeschlagen (Vorlaufzeit +1 Tag)</td><td>ein Tag weniger als der Abstand (bei festem Rhythmus 6 Tage)</td></tr>
        <tr><td>sie weiter zu spät ist, obwohl die Vorlaufzeit am Limit ist</td><td>wächst der Abstand um einen Tag (nur bei „nach Erledigung“)</td><td>das Doppelte deines ursprünglichen Abstands</td></tr>
        <tr><td>sie die letzten 4 Male pünktlich war</td><td>schrumpft die Vorlaufzeit um einen Tag</td><td>0 Tage</td></tr>
      </tbody>
    </table>

    <h2>Was du in der Hand behältst.</h2>
    <ul>
      <li>Jede Änderung kommt mit einem kurzen Hinweis, der sagt, warum („weil es 2 der letzten 3 Male länger gedauert hat“), und mit <strong>Rückgängig</strong>. Auch die Übersicht der Aufgabe zeigt sie.</li>
      <li>Schätzung und Abstand werden nie automatisch verkürzt.</li>
      <li>Nach jeder Änderung beginnt das Zählen von vorn – es passt also nicht jedes Mal etwas an.</li>
      <li>Änderst du Schätzung oder Abstand selbst, ist das der neue Ausgangspunkt.</li>
    </ul>
''',
  why=f'<p class="why"><strong>Warum:</strong> Wer mit einer wiederkehrenden Aufgabe spät dran ist, braucht meist mehr Zeit oder einen früheren Start, nicht mehr Willenskraft. Passt sich der Plan an die Wirklichkeit an, bleibt er machbar – und machbare Pläne sind die, die motivieren. Verspätung gilt als Information, nie als Versagen.</p>\n    <p class="cite">Ryan, R. M., &amp; Deci, E. L. (2000). Self-determination theory and the facilitation of intrinsic motivation, social development, and well-being. <i>American Psychologist, 55</i>(1), 68–78.</p>'),

 ('en', 'evening'): dict(
  title='How the evening reminder finds its time',
  desc='How Vorsatz’s optional evening reminder learns when you actually plan tomorrow: the median of your last evenings, between 17:00 and 23:00, one gentle nudge and never more.',
  pitch=f'You can plan tomorrow the evening before; then the morning only needs a quick check. One gentle reminder helps, but only at a time that suits you. So {V} doesn’t ask you for a time: it learns it from when you actually plan.',
  body=f'''
    <h2>The reminder.</h2>
    <p>One notification in the evening: <strong>Plan tomorrow now?</strong> with <strong>Plan tomorrow</strong>, <strong>In 30 min</strong> and <strong>Dismiss</strong>. “In 30 min” asks once more, and that’s it: no repeated nagging. If tomorrow is already planned, there’s no reminder at all.</p>

    <h2>How it finds its time.</h2>
    <ul>
      <li>{V} notes when you start planning tomorrow in the evening, however you start it: from the reminder, from the Today screen or anywhere else.</li>
      <li>The reminder comes at the <em>median</em> of your last 7 evening start times, so one late night doesn’t move it much.</li>
      <li>It always stays between 17:00 and 23:00.</li>
      <li>Until there are 3 evenings to go on, it comes at 20:00.</li>
    </ul>
    <p>Settings → Planning shows the current time and whether it’s learned; you can reset it there.</p>

    <h2>The morning after.</h2>
    <p>If you planned the evening before, the morning starts with a short re-check instead of a whole planning session: has anything changed overnight? Then the look ahead, and you’re done.</p>
''',
  why=f'<p class="why"><strong>Why:</strong> A prompt works best when it comes at a moment you can actually act on it. A reminder that adapts to your own rhythm stays a helpful nudge instead of becoming noise you learn to swipe away.</p>\n    <p class="cite">Fogg, B. J. (2009). A behavior model for persuasive design. <i>Proceedings of the 4th International Conference on Persuasive Technology</i>, Article 40.</p>'),

 ('de', 'evening'): dict(
  title='Wie die Abenderinnerung ihre Uhrzeit findet',
  desc='Wie die freiwillige Abenderinnerung von Vorsatz lernt, wann du den nächsten Tag wirklich planst: der Median deiner letzten Abende, zwischen 17 und 23 Uhr, ein sanfter Hinweis und nie mehr.',
  pitch=f'Du kannst den nächsten Tag schon am Abend planen; dann braucht der Morgen nur noch einen kurzen Blick. Eine sanfte Erinnerung hilft – aber nur zu einer Zeit, die dir passt. Deshalb fragt dich {V} nicht nach einer Uhrzeit, sondern lernt sie daraus, wann du tatsächlich planst.',
  body=f'''
    <h2>Die Erinnerung.</h2>
    <p>Eine Benachrichtigung am Abend: <strong>Morgen jetzt planen?</strong> mit <strong>Morgen planen</strong>, <strong>In 30 Min.</strong> und <strong>Schließen</strong>. „In 30 Min.“ fragt noch ein einziges Mal – mehr nicht, kein Dauernörgeln. Ist morgen schon geplant, kommt gar keine Erinnerung.</p>

    <h2>Wie sie ihre Uhrzeit findet.</h2>
    <ul>
      <li>{V} merkt sich, wann du abends mit der Planung für morgen anfängst – egal wie: über die Erinnerung, über den Heute-Bildschirm oder anders.</li>
      <li>Die Erinnerung kommt zum <em>Median</em> deiner letzten 7 abendlichen Startzeiten. Ein einzelner später Abend verschiebt sie also kaum.</li>
      <li>Sie bleibt immer zwischen 17 und 23 Uhr.</li>
      <li>Solange es keine 3 Abende gibt, kommt sie um 20 Uhr.</li>
    </ul>
    <p>Unter Einstellungen → Planung siehst du die aktuelle Uhrzeit und ob sie gelernt ist; dort kannst du sie auch zurücksetzen.</p>

    <h2>Am Morgen danach.</h2>
    <p>Hast du am Vorabend geplant, beginnt der Morgen mit einem kurzen Abgleich statt einer ganzen Planung: Hat sich über Nacht etwas geändert? Dann noch der Blick voraus, und fertig.</p>
''',
  why=f'<p class="why"><strong>Warum:</strong> Ein Anstoß wirkt am besten in einem Moment, in dem du auch handeln kannst. Eine Erinnerung, die sich deinem Rhythmus anpasst, bleibt ein hilfreicher Hinweis, statt zu Rauschen zu werden, das man wegwischt.</p>\n    <p class="cite">Fogg, B. J. (2009). A behavior model for persuasive design. <i>Proceedings of the 4th International Conference on Persuasive Technology</i>, Article 40.</p>'),
}

L = {
 'en': dict(home='Home', other='Deutsch', dl='Download for Android', how=f'How {V} works', facts='Android 10+ · Free, no subscription, open source · No account, no tracking, no internet access',
            more='More on how it works.', cta_h='Try it tomorrow morning.', cta_p='Free, no subscription, no ads, open source. For Android 10 and newer.',
            note=f'Something unclear, or does {V} behave differently from what’s described here? Tell me by <a href="mailto:kirill.kronhardt@tu-dortmund.de">email</a> or on <a href="https://github.com/kirkron/vorsatz-app/issues">GitHub</a>.',
            footer='<p><i>Vorsatz</i> is a private, non-commercial project by Kirill Kronhardt and not a service of TU Dortmund University. <a href="{root}">Home</a> · <a href="{root}de/#impressum" hreflang="de">Impressum</a> · Code: Apache License 2.0 · Texts: CC BY 4.0</p>'),
 'de': dict(home='Startseite', other='English', dl='Für Android herunterladen', how=f'So funktioniert {V}', facts='Android 10+ · Kostenlos, ohne Abo, Open Source · Kein Konto, kein Tracking, kein Internetzugriff',
            more='Mehr dazu, wie es funktioniert.', cta_h='Probier’s morgen früh aus.', cta_p='Kostenlos, ohne Abo, ohne Werbung, Open Source. Für Android 10 und neuer.',
            note=f'Ist etwas unklar, oder verhält sich {V} anders als hier beschrieben? Schreib mir per <a href="mailto:kirill.kronhardt@tu-dortmund.de">E-Mail</a> oder auf <a href="https://github.com/kirkron/vorsatz-app/issues">GitHub</a>.',
            footer='<p><i>Vorsatz</i> ist ein privates, nicht-kommerzielles Projekt von Kirill Kronhardt und kein Angebot der TU Dortmund. <a href="{dehome}">Startseite</a> · <a href="{dehome}#impressum">Impressum</a> · <a href="{dehome}#datenschutz">Datenschutz</a> · Code: Apache License 2.0 · Texte: CC BY 4.0</p>'),
}

def rel(frm, to):
    depth = frm.count('/')
    return '../' * depth + to

def page(lang, topic):
    p = PAGES[(lang, topic)]
    t = L[lang]
    path = SLUG[lang][topic]
    other = 'de' if lang == 'en' else 'en'
    root = rel(path, '')
    home = rel(path, '' if lang == 'en' else 'de/')
    links = {k: rel(path, SLUG[lang][k]) for k in TOPICS}
    body = p['body'].replace('{estimates}', links['estimates']).replace('{recurring}', links['recurring']).replace('{suggestions}', links['suggestions'])
    nav = '\n'.join(f'      <li><a href="{links[k]}">{NAV[lang][k]}</a></li>' for k in TOPICS if k != topic)
    title = f'Vorsatz – {p["title"]}'
    en_url, de_url = SITE + SLUG['en'][topic], SITE + SLUG['de'][topic]
    return f'''<!doctype html>
<html lang="{lang}">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <!-- GENERATED by tools/site/make-explainers.py (D-98). Edit the generator, not this file. -->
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
  <link rel="stylesheet" href="{root}assets/site.css?v={CSSV}">
</head>
<body>
<div class="wrap">
  <header class="top"><a href="{home}">{t['home']}</a><a href="{rel(path, SLUG[other][topic])}" hreflang="{other}" lang="{other}">{t['other']}</a><a href="https://github.com/kirkron/vorsatz-app">GitHub</a></header>

  <section class="hero">
    <div class="id">
      <a href="{home}"><img src="{root}assets/mark.svg" alt="{'Vorsatz home' if lang == 'en' else 'Vorsatz Startseite'}" width="120" height="120"></a>
      <h1>Vorsatz <span class="what">{p['title']}.</span></h1>
    </div>
    <p class="pitch">{p['pitch']}</p>
    <div class="cta">
      <a class="btn primary" href="https://github.com/kirkron/vorsatz-app/releases/latest">{t['dl']}</a>
      <a class="btn ghost" href="{home}">{t['how']}</a>
    </div>
    <p class="facts">{t['facts']}</p>
  </section>

  <main class="explainer">
{body}
    {p['why']}

    <h2>{t['more']}</h2>
    <ul class="more-links">
{nav}
    </ul>
    <p class="note">{t['note']}</p>

    <section class="cta-band">
      <h2>{t['cta_h']}</h2>
      <p>{t['cta_p']}</p>
      <a class="btn primary" href="https://github.com/kirkron/vorsatz-app/releases/latest">{t['dl']}</a>
    </section>
  </main>

  <footer>
    {t['footer'].format(root=root, dehome=rel(path, 'de/'))}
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
