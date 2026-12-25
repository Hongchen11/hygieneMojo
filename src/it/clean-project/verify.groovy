import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
assert log.contains('BUILD SUCCESS')
assert log.contains('HygieneMojo: all checks passed')
assert !log.contains('HygieneMojo Report')

def report = new JsonSlurper().parse(new File(basedir, 'target/hygiene-report.json'))
assert report.passed == true
assert report.summary.errors == 0
assert report.summary.warnings == 0 : "unexpected warnings: ${report.findings}"
assert report.findings.every { it.ruleId != 'HM-BLD-001' }

def sarif = new JsonSlurper().parse(new File(basedir, 'target/hygiene-report.sarif'))
assert sarif.version == '2.1.0'
assert sarif.runs[0].results.every { it.level == 'note' }

return true
