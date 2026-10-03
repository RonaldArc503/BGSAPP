package com.ronaldcolocho.guerrerobarbershop.facefilter

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

/**
 * Local live face-shape recommendations. It deliberately has no dependency on
 * presentation.faceanalysis or on FaceShapeClassifier.
 */
class FilterFaceActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { FilterFaceScreen(onClose = ::finish) }
    }

    companion object {
        fun newIntent(context: Context) = Intent(context, FilterFaceActivity::class.java)
    }
}
