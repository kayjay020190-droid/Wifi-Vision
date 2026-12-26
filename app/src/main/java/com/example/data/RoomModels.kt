package com.example.data

enum class RoomViewMode(val label: String) {
    ROOM_3D("3D"),
    ROOM_2D("2D")
}

enum class RoomSize(val label: String, val meters: Float) {
    SMALL("4m", 4f),
    MEDIUM("6m", 6f),
    LARGE("8m", 8f)
}

enum class LandmarkType(
    val label: String,
    val widthM: Float,
    val depthM: Float,
    val heightM: Float
) {
    WALL("Wall", 1.2f, 0.22f, 2.2f),
    DESK("Desk", 1.2f, 0.7f, 0.8f),
    DOOR("Door", 0.9f, 0.14f, 2.0f),
    METAL("Metal", 0.7f, 0.7f, 1.4f)
}

data class Vec3(
    val x: Float,
    val y: Float,
    val z: Float
)

data class RoomLandmark(
    val id: Long,
    val type: LandmarkType,
    val xMeters: Float,
    val zMeters: Float,
    val rotationDeg: Float = 0f
)

data class TrackPoint(
    val xMeters: Float,
    val zMeters: Float,
    val timestampMs: Long
)

data class TrackedSkeletonEntity(
    val id: String,
    val label: String,
    val state: ObstructionState,
    val xMeters: Float,
    val zMeters: Float,
    val azimuthDeg: Float,
    val distanceMeters: Float,
    val deltaDbm: Float,
    val varianceSigma: Float,
    val motionEnergy: Float,
    val confidencePercent: Int,
    val lastUpdatedMs: Long,
    val trail: List<TrackPoint> = emptyList()
)

data class SkeletonJoints(
    val head: Vec3,
    val neck: Vec3,
    val leftShoulder: Vec3,
    val rightShoulder: Vec3,
    val leftElbow: Vec3,
    val rightElbow: Vec3,
    val leftWrist: Vec3,
    val rightWrist: Vec3,
    val spineMid: Vec3,
    val pelvis: Vec3,
    val leftHip: Vec3,
    val rightHip: Vec3,
    val leftKnee: Vec3,
    val rightKnee: Vec3,
    val leftAnkle: Vec3,
    val rightAnkle: Vec3
) {
    fun bonePairs(): List<Pair<Vec3, Vec3>> = listOf(
        head to neck,
        neck to leftShoulder,
        neck to rightShoulder,
        leftShoulder to rightShoulder,
        leftShoulder to leftElbow,
        leftElbow to leftWrist,
        rightShoulder to rightElbow,
        rightElbow to rightWrist,
        neck to spineMid,
        spineMid to pelvis,
        pelvis to leftHip,
        pelvis to rightHip,
        leftHip to rightHip,
        leftHip to leftKnee,
        leftKnee to leftAnkle,
        rightHip to rightKnee,
        rightKnee to rightAnkle
    )

    fun allJoints(): List<Vec3> = listOf(
        head, neck, leftShoulder, rightShoulder,
        leftElbow, rightElbow, leftWrist, rightWrist,
        spineMid, pelvis, leftHip, rightHip,
        leftKnee, rightKnee, leftAnkle, rightAnkle
    )
}
