package app.iris.capabilities.school

import android.content.Context
import app.iris.capabilities.Capability
import app.iris.skills.UntisService
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** The capabilities of the core's module `school`. */
@Module
@InstallIn(SingletonComponent::class)
internal interface SchoolBindings {
    @Binds @IntoSet fun nextLesson(capability: SchoolNextLesson): Capability
    @Binds @IntoSet fun timetable(capability: SchoolTimetable): Capability
    @Binds @IntoSet fun cancelled(capability: SchoolCancelled): Capability
    @Binds @IntoSet fun homework(capability: SchoolHomework): Capability
    @Binds @IntoSet fun exams(capability: SchoolExams): Capability
    @Binds @IntoSet fun messages(capability: SchoolMessages): Capability

    companion object {
        @Provides fun untis(@ApplicationContext context: Context) = UntisService(context)
    }
}
