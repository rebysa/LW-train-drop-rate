const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

for (const file of ['recovered-legx/ocr.html']) {
  const html = fs.readFileSync(file, 'utf8');
  // Compile every inline script too, including the Android import bridge.
  for (const match of html.matchAll(/<script\b[^>]*>([\s\S]*?)<\/script>/g)) {
    new vm.Script(match[1], { filename: file });
  }
  const context = vm.createContext({ myNameEl: { value: 'Mario' } });
  for (const name of ['normalizeKey', 'canonicalizeName', 'rosterMatch',
    'pickBest', 'sameNameExact', 'mergeDetections', 'buildPlayers']) {
    const start = html.indexOf(`function ${name}(`);
    assert.ok(start >= 0, name);
    let end = html.indexOf('{', start) + 1;
    let depth = 1;
    while (depth) {
      if (html[end] === '{') depth++;
      if (html[end] === '}') depth--;
      end++;
    }
    vm.runInContext(html.slice(start, end), context);
  }
  vm.runInContext('let roster=[{orig:"Mario",key:normalizeKey("Mario")}];', context);
  assert.equal(context.rosterMatch('Maria'), null);
  assert.equal(context.canonicalizeName('Maria'), 'Maria');
  assert.equal(context.rosterMatch(' mario '), 'Mario');
  const reading = (name, points = 1000000) => ({ name, points, source: 'scan' });
  const players = context.buildPlayers([
    reading('Mario'), reading('Maria'), reading('Luigi'),
    reading('AB-CD'), reading('ABCD'), reading('李明'), reading('王明'),
    reading('Maria'), reading('Maria', 1100000),
  ]);
  assert.equal(players.length, 7, 'Different names survive equal points; repeated readings merge');
  const maria = players.find(p => p.name === 'Maria');
  assert.equal(maria.inRoster, false);
  assert.equal(maria.points, 1000000, 'Majority score retained');
  assert.equal(maria.uncertain, true);
  assert.equal(players.find(p => p.name === 'Mario').inRoster, true);
  vm.runInContext('roster=[];', context);
  const withoutRoster = context.buildPlayers([
    reading('Mario'), reading('Maria'), reading('Luigi'),
  ]);
  assert.equal(withoutRoster.length, 3, 'Roster absence does not remove players');
  console.log(`${file}: identity regression checks passed`);
}
