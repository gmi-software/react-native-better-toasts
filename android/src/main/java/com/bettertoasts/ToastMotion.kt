package com.bettertoasts

import android.animation.ValueAnimator
import android.view.View
import android.view.ViewPropertyAnimator
import android.view.animation.PathInterpolator

/** Material 3 motion tokens. */
internal object ToastMotion {
  val emphasizedDecelerate = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
  val emphasizedAccelerate = PathInterpolator(0.3f, 0f, 0.8f, 0.15f)
  val standard = PathInterpolator(0.2f, 0f, 0f, 1f)
  const val ENTER_MS = 400L
  const val EXIT_MS = 200L
  const val SWAP_OUT_MS = 150L
  const val SWAP_IN_MS = 300L
  /** Size change of a toast updated in place. */
  const val MORPH_MS = 350L
  /** The bottom toast following the keyboard or navigation bar. */
  const val INSET_MS = 250L

  /** False when the user turned animations off ("Remove animations"). */
  val animationsEnabled: Boolean
    get() = ValueAnimator.areAnimatorsEnabled()

  /** Redraws the parent every frame so its shadow follows the toast. */
  fun ViewPropertyAnimator.withShadow(view: View): ViewPropertyAnimator =
    setUpdateListener { (view.parent as? View)?.invalidate() }
}
