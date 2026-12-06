package com.dinesh.raindrop.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Walks the paths people use most (start, scroll collections, open a list, scroll it, open a
 * bookmark, go back, search) so their code is compiled ahead of time on install.
 * Run it with ./gradlew :app:generateReleaseBaselineProfile and a device attached.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(packageName = "com.dinesh.raindrop", includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()

        // The sample data takes any token; the real API will need one in the instrumentation args.
        device.findObject(By.clazz("android.widget.EditText"))?.let { field ->
            field.text = "baseline-profile"
            device.findObject(By.text("Sign in"))?.click()
        }
        device.wait(Until.hasObject(By.text("All")), 10_000)

        device.findObject(By.scrollable(true))?.fling(Direction.DOWN)
        device.findObject(By.scrollable(true))?.fling(Direction.UP)
        device.waitForIdle()

        device.findObject(By.text("All"))?.click()
        device.wait(Until.hasObject(By.scrollable(true)), 5_000)
        device.waitForIdle()
        repeat(2) { device.findObject(By.scrollable(true))?.fling(Direction.DOWN) }
        device.findObject(By.scrollable(true))?.fling(Direction.UP)
        device.waitForIdle()

        // Open the first bookmark on screen, which runs the shared cover transition both ways.
        device.findObject(By.scrollable(true))?.children?.getOrNull(2)?.click()
        device.waitForIdle()
        device.pressBack()
        device.waitForIdle()
        device.pressBack()

        device.findObject(By.text("Search"))?.click()
        device.wait(Until.hasObject(By.clazz("android.widget.EditText")), 5_000)
        device.findObject(By.clazz("android.widget.EditText"))?.text = "design"
        device.waitForIdle()
    }
}
