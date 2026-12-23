import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
assert log.contains('BUILD FAILURE')
assert log.contains('ERROR-level hygiene violations')

def report = new JsonSlurper().parse(new File(basedir, 'target/hygiene-report.json'))
assert report.passed == false

def rules = report.findings*.ruleId as Set
['HM-GOV-002', 'HM-GOV-003', 'HM-DEP-001', 'HM-DEP-004', 'HM-DEP-005',
 'HM-SEC-001', 'HM-SEC-003', 'HM-SRC-001', 'HM-SRC-004', 'HM-BLD-001', 'HM-AI-001', 'HM-DB-002'].each {
    assert rules.contains(it) : "missing ${it} in ${rules}"
}

// three marker lines in App.java
assert report.findings.count { it.ruleId == 'HM-SRC-001' } == 3

// one is waived, the waiver for the license is over
assert report.findings.count { it.ruleId == 'HM-SEC-001' } == 1
assert log.contains('waived until 2999-12-31 (demo data)')
assert report.findings.find { it.ruleId == 'HM-GOV-002' }.message.contains('expired on 2020-01-31')

// the secret value must never end up in the report
assert !new File(basedir, 'target/hygiene-report.json').text.contains('hunter2')

def sarif = new JsonSlurper().parse(new File(basedir, 'target/hygiene-report.sarif'))
def results = sarif.runs[0].results
assert results.size() == report.findings.size()
def secret = results.find { it.ruleId == 'HM-SEC-001' }
assert secret.locations[0].physicalLocation.artifactLocation.uri == 'src/main/resources/application.properties'
assert secret.locations[0].physicalLocation.region.startLine == 2

def snapshot = results.find { it.ruleId == 'HM-DEP-001' }
assert snapshot.locations[0].physicalLocation.artifactLocation.uri == 'pom.xml'
assert snapshot.locations[0].physicalLocation.region.startLine > 0

return true
