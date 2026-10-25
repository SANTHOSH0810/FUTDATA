package com.santhosh.futdata.ml

import android.content.Context
import com.santhosh.futdata.data.local.Shot
import org.json.JSONObject
import kotlin.math.acos
import kotlin.math.exp
import kotlin.math.hypot

private const val SHOT_TYPE_PREFIX = "shot_type_"
private const val PENALTY_SHOT_TYPE = "Penalty"
private const val HEADER_BODY_PART = "Head"
private const val PENALTY_XG = 0.76

private val GOAL_CENTER = 120.0 to 40.0
private val POST_LEFT = 120.0 to 36.0
private val POST_RIGHT = 120.0 to 44.0

/**
 * Scores shots with the logistic regression trained in ml/scripts/train.py.
 * Feature maths here must stay byte-for-byte equivalent to that script's
 * distance/angle/is_header/shot-type computations, or predictions will diverge.
 */
class XgModel private constructor(
    private val featureNames: List<String>,
    private val coefficients: DoubleArray,
    private val intercept: Double
) {

    fun predict(shot: Shot): Float =
        predict(shot.x.toDouble(), shot.y.toDouble(), shot.bodyPart, shot.shotType).toFloat()

    fun predict(x: Double, y: Double, bodyPart: String, shotType: String): Double {
        if (shotType == PENALTY_SHOT_TYPE) return PENALTY_XG

        val (distance, angle) = distanceAndAngle(x, y)
        val isHeader = if (bodyPart == HEADER_BODY_PART) 1.0 else 0.0

        var z = intercept
        for (i in featureNames.indices) {
            val value = when (val name = featureNames[i]) {
                "distance" -> distance
                "angle" -> angle
                "is_header" -> isHeader
                // Any shot type without its own one-hot column (including the
                // dropped reference category "Open Play", and any type unseen
                // during training, e.g. "Kick Off") contributes 0 here, exactly
                // as pandas.get_dummies leaves it in the Python training script.
                else -> if (shotType == name.removePrefix(SHOT_TYPE_PREFIX)) 1.0 else 0.0
            }
            z += coefficients[i] * value
        }
        return 1.0 / (1.0 + exp(-z))
    }

    /** Exposes the same distance/angle-to-goal geometry [predict] uses, for display purposes. */
    fun distanceAndAngle(x: Double, y: Double): Pair<Double, Double> {
        val distance = hypot(GOAL_CENTER.first - x, GOAL_CENTER.second - y)
        val angle = angleToGoal(x, y)
        return distance to angle
    }

    private fun angleToGoal(x: Double, y: Double): Double {
        val v1x = POST_LEFT.first - x
        val v1y = POST_LEFT.second - y
        val v2x = POST_RIGHT.first - x
        val v2y = POST_RIGHT.second - y

        val n1 = hypot(v1x, v1y)
        val n2 = hypot(v2x, v2y)
        if (n1 == 0.0 || n2 == 0.0) return 0.0

        val cosAngle = ((v1x * v2x + v1y * v2y) / (n1 * n2)).coerceIn(-1.0, 1.0)
        return acos(cosAngle)
    }

    companion object {
        fun load(context: Context): XgModel {
            val json = context.assets.open("coefficients.json").bufferedReader()
                .use { it.readText() }
            return fromJson(json)
        }

        fun fromJson(json: String): XgModel {
            val obj = JSONObject(json)
            val namesArr = obj.getJSONArray("feature_names")
            val coefArr = obj.getJSONArray("coefficients")
            val names = (0 until namesArr.length()).map { namesArr.getString(it) }
            val coefs = DoubleArray(coefArr.length()) { coefArr.getDouble(it) }
            return XgModel(names, coefs, obj.getDouble("intercept"))
        }
    }
}
