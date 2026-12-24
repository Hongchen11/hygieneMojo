import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
assert log.contains('BUILD SUCCESS')

def json = new JsonSlurper()
def root = json.parse(new File(basedir, 'target/hygiene-report.json'))
def moduleA = json.parse(new File(basedir, 'module-a/target/hygiene-report.json'))
def moduleB = json.parse(new File(basedir, 'module-b/target/hygiene-report.json'))

def repoWide = ['FileExistenceValidator', 'GitignoreValidator', 'HardcodedSecretValidator',
                'SensitiveFileValidator', 'LargeFileValidator', 'MergeConflictValidator',
                'TodoCommentValidator', 'SystemOutValidator', 'ConventionalCommitValidator']

// modules have no README/LICENSE/.gitignore, so if repo-wide checks ran there they would complain
[moduleA, moduleB].each { report ->
    assert report.findings.every { !(it.validator in repoWide) } : "repo-wide check ran in a module: ${report.findings}"
}

// the root ran the repo-wide checks and found nothing, test resources included
assert root.findings.every { it.ruleId != 'HM-SEC-001' }
assert root.findings.every { it.ruleId != 'HM-GOV-001' && it.ruleId != 'HM-GOV-002' }

assert moduleA.findings.every { it.ruleId != 'HM-DEP-001' }
// module-a names the plugin without a version, the parent pins it in its own plugins
assert moduleA.findings.every { it.ruleId != 'HM-DEP-005' } : "version from the parent was not seen: ${moduleA.findings}"
// fake-lib is reported, the sibling module-a is a snapshot too but part of this build
assert moduleB.findings.count { it.ruleId == 'HM-DEP-001' } == 1
assert moduleB.findings.find { it.ruleId == 'HM-DEP-001' }.message.contains('fake-lib')

// sarif paths are relative to the reactor root so code scanning can find the file
def sarifB = json.parse(new File(basedir, 'module-b/target/hygiene-report.sarif'))
def snapshot = sarifB.runs[0].results.find { it.ruleId == 'HM-DEP-001' }
assert snapshot.locations[0].physicalLocation.artifactLocation.uri == 'module-b/pom.xml'

// the report of the root has the findings of all modules, it is the one that gets uploaded
def sarifRoot = json.parse(new File(basedir, 'target/hygiene-report.sarif'))
assert sarifRoot.runs[0].results.count { it.ruleId == 'HM-DEP-001' } == 1
assert sarifRoot.runs[0].results.find { it.ruleId == 'HM-DEP-001' } == snapshot
assert root.findings.every { it.ruleId != 'HM-DEP-001' }

// module-c is clean and built after module-b, which has a finding: it prints one line only,
// the root SARIF path must not be logged again for it
def moduleC = json.parse(new File(basedir, 'module-c/target/hygiene-report.json'))
assert moduleC.findings.isEmpty() : "module-c should be clean: ${moduleC.findings}"
def afterModuleC = log.substring(log.indexOf('Building module-c'))
assert afterModuleC.contains('HygieneMojo: all checks passed')
assert !afterModuleC.contains('SARIF report written') : 'clean module after a dirty one printed a second line'

return true
