package barservice.impl

object BarImpl extends barservice.api.BarGreeter, fooservice.api.FooGreeter:
  def greet(name: String): String = s"${commons.db.Db.greeting} from bar, $name"

@main def runBar(): Unit = println(BarImpl.greet("nosbt"))
