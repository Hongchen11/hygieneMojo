// fake credentials in module test resources must be ignored when scanning from the root
def f = new File(basedir, 'module-a/src/test/resources/application.properties')
f.parentFile.mkdirs()
f.text = 'db.pass' + 'word=hunter2hunter2\n'
return true
