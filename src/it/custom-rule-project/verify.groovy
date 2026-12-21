import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
assert log.contains('BUILD FAILURE')
assert log.contains('ERROR-level hygiene violations')
assert log.contains('1 finding(s) from 1 SPI rule(s)')

def report = new JsonSlurper().parse(new File(basedir, 'target/hygiene-report.json'))
def custom = report.findings.findAll { it.ruleId == 'ACME-001' }
assert custom.size() == 1
assert custom[0].validator == 'Artifact id prefix'
assert custom[0].message.contains('custom-rule-project')

// a rule the plugin has no catalog entry for still makes a valid sarif rule
def run = new JsonSlurper().parse(new File(basedir, 'target/hygiene-report.sarif')).runs[0]
assert run.tool.driver.rules.find { it.id == 'ACME-001' }.name == 'Artifact id prefix'
assert run.results.find { it.ruleId == 'ACME-001' }.level == 'error'

return true
