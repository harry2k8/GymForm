package com.gymform.di

import com.gymform.camera.CameraGuide
import com.gymform.camera.DefaultCameraGuide
import com.gymform.exercise.DefaultExerciseRepository
import com.gymform.exercise.ExerciseRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ExerciseModule {

    @Binds
    @Singleton
    abstract fun bindExerciseRepository(impl: DefaultExerciseRepository): ExerciseRepository

    @Binds
    @Singleton
    abstract fun bindCameraGuide(impl: DefaultCameraGuide): CameraGuide
}
