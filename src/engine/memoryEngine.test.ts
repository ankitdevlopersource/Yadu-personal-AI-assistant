import test from 'node:test';
import assert from 'node:assert/strict';
import {
  analyzeTurnForMemory,
  createAnkitOwnerMemories,
  createAnkitOwnerProfile,
  FRESH_USER_PROFILE,
  jaccardSimilarity,
  retrieveRelevantMemories,
} from './memoryEngine';

test('memoryEngine skips ephemeral turns and extracts profile/behavior/project memories', () => {
  const eph = analyzeTurnForMemory('Hello', []);
  assert.equal(eph.ignoredEphemeral, true);
  assert.equal(eph.autoSaved.length, 0);

  const weatherEph = analyzeTurnForMemory('What is the weather in Nawada', []);
  assert.equal(weatherEph.ignoredEphemeral, true);

  const nameRes = analyzeTurnForMemory('My name is Aarav', [], { now: 1000 });
  assert.equal(nameRes.ignoredEphemeral, false);
  assert.equal(nameRes.autoSaved.length, 1);
  assert.equal(nameRes.autoSaved[0].category, 'profile');
  assert.equal(nameRes.autoSaved[0].key, 'user.name');

  const styleRes = analyzeTurnForMemory('Always explain in Hinglish step by step', [], { now: 1001 });
  assert.equal(styleRes.autoSaved[0]?.category, 'behavior');

  const projRes = analyzeTurnForMemory('I am building an autonomous robotics rover', [], { now: 1002 });
  assert.equal(projRes.pendingSuggestions[0]?.category, 'episodic');
});

test('memoryEngine deduplicates, flags key conflicts, and gates sensitive details', () => {
  const existing = analyzeTurnForMemory('My name is Ankit', [], { now: 100 }).autoSaved;

  // Near-identical memory is deduplicated
  const dup = analyzeTurnForMemory('My name is Ankit', existing, { now: 200 });
  assert.equal(dup.autoSaved.length, 0);
  assert.equal(dup.pendingSuggestions.length, 0);

  // Conflicting name triggers approval suggestion instead of blind overwrite
  const conflict = analyzeTurnForMemory('My name is Vikram', existing, { now: 300 });
  assert.equal(conflict.autoSaved.length, 0);
  assert.equal(conflict.pendingSuggestions.length, 1);
  assert.equal(conflict.pendingSuggestions[0].conflictWithId, existing[0].id);

  // Sensitive details require explicit approval
  const sensitive = analyzeTurnForMemory('Remember that my bank PIN is 4821', [], { now: 400 });
  assert.equal(sensitive.autoSaved.length, 0);
  assert.equal(sensitive.pendingSuggestions.length, 1);
  assert.equal(sensitive.pendingSuggestions[0].sensitive, true);
});

test('memoryEngine defaults to Fresh Empty Profile, supports Ankit Owner Preset, and ranks relevant retrieval', () => {
  assert.equal(FRESH_USER_PROFILE.name, '');
  assert.equal(FRESH_USER_PROFILE.isOwnerPreset, false);

  const ownerProfile = createAnkitOwnerProfile(100);
  assert.equal(ownerProfile.name, 'Ankit');
  assert.equal(ownerProfile.isOwnerPreset, true);
  assert.ok(ownerProfile.projects.includes('Spark KHOJ'));
  assert.ok(ownerProfile.projects.includes('Health Heaven'));

  const ownerMemories = createAnkitOwnerMemories(100);
  const top = retrieveRelevantMemories('Tell me about my Spark KHOJ and Health Heaven projects', ownerMemories, 2);
  assert.equal(top[0].key, 'user.projects');
  assert.ok(jaccardSimilarity('Spark KHOJ Health Heaven', 'Spark KHOJ Health Heaven') === 1);
});
