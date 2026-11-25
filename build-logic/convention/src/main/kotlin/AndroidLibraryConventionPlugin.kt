import com.android.build.api.dsl.LibraryExtension
import dev.streamforge.buildlogic.addAndroidUnitTestDependencies
import dev.streamforge.buildlogic.configureAndroidLibrary
import dev.streamforge.buildlogic.configureKotlin
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.library")
        extensions.configure<LibraryExtension> { configureAndroidLibrary(this) }
        configureKotlin()
        addAndroidUnitTestDependencies()
    }
}
