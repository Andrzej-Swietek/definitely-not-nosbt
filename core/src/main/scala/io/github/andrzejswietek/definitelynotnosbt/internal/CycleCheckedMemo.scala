package io.github.andrzejswietek.definitelynotnosbt.internal

import java.util.concurrent.atomic.AtomicReference
import scala.util.{Failure, Success, Try}
import scala.util.control.Exception.ultimately

/**
 * Computes a value once and caches it. A request made by the computation itself fails with
 * `IllegalStateException(cycleMessage)`, where a `lazy val` would block forever. A failed computation, fatal
 * errors included, is not cached: the next request runs it again.
 */
final class CycleCheckedMemo[A](cycleMessage: => String, compute: () => A):
  import CycleCheckedMemo.State

  private val state = AtomicReference[State[A]](State.Empty)

  def get: A = synchronized(attempt).get

  private def attempt: Try[A] =
    state.get match
      case State.Ready(value) => Success(value)
      case State.Computing    => Failure(IllegalStateException(cycleMessage))
      case State.Empty        => computeAndStore()

  private def computeAndStore(): Try[A] =
    state.set(State.Computing)
    ultimately(state.compareAndSet(State.Computing, State.Empty)) {
      Try(compute()).map { value =>
        state.set(State.Ready(value))
        value
      }
    }

object CycleCheckedMemo:
  private enum State[+A]:
    case Empty
    case Computing
    case Ready(value: A)
