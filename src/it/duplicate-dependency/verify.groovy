import groovy.json.JsonSlurper

def report = new JsonSlurper().parse(new File(basedir, 'target/hygiene-report.json'))
assert report.findings.count { it.ruleId == 'HM-DEP-004' } == 1

return true
