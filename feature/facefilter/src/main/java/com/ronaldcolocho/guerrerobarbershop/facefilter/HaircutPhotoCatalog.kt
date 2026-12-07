package com.ronaldcolocho.guerrerobarbershop.facefilter

data class HaircutPhoto(
    val index: Int,
    val photoId: String,
    val sourceUrl: String,
    val title: String,
    val detail: String,
    val recommendedFor: Set<FaceMorphology>,
    val credit: String? = null
) {
    val assetPath: String get() = "file:///android_asset/haircuts/hombre-${index.toString().padStart(2, '0')}.jpg"

    val aiCorteId: String
        get() = when (index) {
            1, 15, 23 -> "buzz_cut_fade"
            2, 3, 5 -> "textured_crop"
            4 -> "french_crop"
            6, 7, 10 -> "curly_fade"
            8, 12, 13, 21 -> "low_fade_side_part"
            11, 22, 24, 25, 27 -> "quiff_taper"
            16, 17 -> "modern_mullet"
            19 -> "slick_back_taper"
            20, 26 -> "slick_back_taper"
            else -> "textured_crop"
        }
}

/** Reviewed haircut attributes, not inferred identity or face shape of the photographed person.
 * Source inventory: art/hair/reference-catalog.json. Editorial review: docs/CORTES_POR_ROSTRO.md.
 * Empty compatibility explicitly excludes unsuitable source material (photo 18).
 */
object HaircutPhotoCatalog {
    val photos: List<HaircutPhoto> = listOf(
        HaircutPhoto(1, "hombre_1780604399732_9kueeuk", "https://res.cloudinary.com/drz8epbgr/image/upload/v1780604399/barber/photos/hombre/hombre_1780604398782_yu7otmm_0_sin_titulo_900_x_800_px_85ea6458-f638-4491-9ab8-71281f416ada.webp",
            "Corte militar con degradado", "Largo muy corto y contorno definido.", setOf(FaceMorphology.OVAL, FaceMorphology.SQUARE)),
        HaircutPhoto(2, "hombre_1781217680169_748zojw", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781217679/barber/photos/hombre/hombre_1781217678318_c6qku53_0_images.jpg",
            "Corto texturizado con degradado", "Textura corta arriba y laterales despejados.", setOf(FaceMorphology.OVAL, FaceMorphology.SQUARE, FaceMorphology.ROUND)),
        HaircutPhoto(3, "hombre_1781217690200_3vtr7e7", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781217689/barber/photos/hombre/hombre_1781217689171_52b4cru_0_corte-de-pelo-hombre-texturizado-con-flequillo.jpg",
            "Crop texturizado", "Flequillo corto hacia delante y textura compacta.", setOf(FaceMorphology.OVAL, FaceMorphology.SQUARE, FaceMorphology.RECTANGULAR, FaceMorphology.HEART)),
        HaircutPhoto(4, "hombre_1781217779766_3c41jgk", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781217779/barber/photos/hombre/hombre_1781217779038_sesau7q_0_16947632993565.jpg",
            "Crop con flequillo lateral", "Flequillo con movimiento y poca altura superior.", setOf(FaceMorphology.OVAL, FaceMorphology.SQUARE, FaceMorphology.RECTANGULAR, FaceMorphology.HEART)),
        HaircutPhoto(5, "hombre_1781305676183_0zzv325_0", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781305675/barber/photos/hombre/hombre_1781305674678_pusw7uc_0_1000122295.jpg",
            "Cresta corta texturizada", "Frente levantado y laterales degradados.", setOf(FaceMorphology.OVAL, FaceMorphology.ROUND, FaceMorphology.SQUARE)),
        HaircutPhoto(6, "hombre_1781305677007_jt18k1j_1", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781305676/barber/photos/hombre/hombre_1781305676296_3uz9zip_1_1000139856.jpg",
            "Rizos con degradado", "Rizos altos y definidos con laterales cortos.", setOf(FaceMorphology.OVAL, FaceMorphology.ROUND, FaceMorphology.SQUARE, FaceMorphology.TRIANGULAR)),
        HaircutPhoto(7, "hombre_1781305677971_3jtouy0_2", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781305677/barber/photos/hombre/hombre_1781305677124_p9q44f8_2_1000153622.jpg",
            "Rizos con taper bajo", "Volumen rizado y transición baja en la nuca.", setOf(FaceMorphology.OVAL, FaceMorphology.SQUARE, FaceMorphology.TRIANGULAR)),
        HaircutPhoto(8, "hombre_1781305679092_2ky4m1w_3", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781305678/barber/photos/hombre/hombre_1781305678087_xb3nn2s_3_1000175711.jpg",
            "Ondulado con raya lateral", "Movimiento lateral y volumen moderado en las sienes.", setOf(FaceMorphology.OVAL, FaceMorphology.DIAMOND, FaceMorphology.TRIANGULAR)),
        HaircutPhoto(9, "hombre_1781305680112_w6vyl7e_4", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781305679/barber/photos/hombre/hombre_1781305679210_zf4l4df_4_1000175714.jpg",
            "Ondulado corto con degradado", "Textura superior corta y nuca degradada; vista posterior.", setOf(FaceMorphology.OVAL, FaceMorphology.SQUARE)),
        HaircutPhoto(10, "hombre_1781305682469_h1r9zcf_5", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781305680/barber/photos/hombre/hombre_1781305680228_6ze7mk4_5_1000175713.jpg",
            "Rizos cortos con degradado medio", "Rizos compactos y laterales limpios; vista posterior.", setOf(FaceMorphology.OVAL, FaceMorphology.ROUND, FaceMorphology.SQUARE)),
        HaircutPhoto(11, "hombre_1781305684422_tkzr3y8_6", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781305682/barber/photos/hombre/hombre_1781305682586_bb9l9oe_6_1000175712.jpg",
            "Quiff ondulado", "Frente elevado con ondas y degradado suave.", setOf(FaceMorphology.OVAL, FaceMorphology.ROUND)),
        HaircutPhoto(12, "hombre_1781305685652_a0yz698_7", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781305685/barber/photos/hombre/hombre_1781305684551_9638935_7_1000175715.jpg",
            "Corto clásico con taper", "Largo superior contenido y laterales con transición suave.", setOf(FaceMorphology.OVAL, FaceMorphology.SQUARE, FaceMorphology.RECTANGULAR, FaceMorphology.HEART)),
        HaircutPhoto(13, "hombre_1781305686972_0ohibpb_8", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781305686/barber/photos/hombre/hombre_1781305685838_6y3wkgb_8_1000175716.jpg",
            "Peinado lateral corto", "Dirección lateral y altura moderada con degradado bajo.", setOf(FaceMorphology.OVAL, FaceMorphology.SQUARE, FaceMorphology.RECTANGULAR, FaceMorphology.HEART)),
        HaircutPhoto(14, "hombre_1781305688305_m4fl9xj_9", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781305687/barber/photos/hombre/hombre_1781305687108_43omf6z_9_1000175717.jpg",
            "Ondulado con largo en nuca", "Textura suave hacia delante y volumen posterior conservado.", setOf(FaceMorphology.OVAL, FaceMorphology.DIAMOND, FaceMorphology.TRIANGULAR, FaceMorphology.RECTANGULAR)),
        HaircutPhoto(15, "hombre_1781305689529_yquuf6g_10", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781305688/barber/photos/hombre/hombre_1781305688423_vdsk4o9_10_1000175720.jpg",
            "Rapado con degradado alto", "Cabello muy corto arriba y laterales a piel.", setOf(FaceMorphology.OVAL, FaceMorphology.SQUARE)),
        HaircutPhoto(16, "hombre_1781305690648_ncxq74b_11", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781305690/barber/photos/hombre/hombre_1781305689644_ql6654p_11_1000175719.jpg",
            "Mullet con quiff", "Volumen frontal alto y nuca larga.", setOf(FaceMorphology.OVAL, FaceMorphology.ROUND, FaceMorphology.TRIANGULAR)),
        HaircutPhoto(17, "hombre_1781305692688_b6r95ic_12", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781305691/barber/photos/hombre/hombre_1781305690801_mdkh17h_12_1000175718.jpg",
            "Mullet corto texturizado", "Textura superior y largo posterior con transición lateral.", setOf(FaceMorphology.OVAL, FaceMorphology.SQUARE)),
        HaircutPhoto(18, "hombre_1781305694143_iaf05el_13", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781305693/barber/photos/hombre/hombre_1781305692803_ostc93w_13_1000175730.jpg",
            "Captura de galería", "Contiene varios cortes e interfaz de una app; no representa un corte único.", setOf()),
        HaircutPhoto(19, "hombre_1781305923522_wuzs4bv_0", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781305922/barber/photos/hombre/hombre_1781305922005_olkzqt1_0_1000379195.jpg",
            "Peinado hacia atrás con taper", "Volumen moderado hacia atrás y laterales conservados.", setOf(FaceMorphology.OVAL, FaceMorphology.DIAMOND, FaceMorphology.TRIANGULAR)),
        HaircutPhoto(20, "hombre_1781305924617_unek821_1", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781305924/barber/photos/hombre/hombre_1781305923635_i3nupi2_1_1000379196.jpg",
            "Capas onduladas con largo en nuca", "Ondas con amplitud lateral y textura suave.", setOf(FaceMorphology.OVAL, FaceMorphology.DIAMOND, FaceMorphology.TRIANGULAR, FaceMorphology.RECTANGULAR)),
        HaircutPhoto(21, "hombre_1781305925593_kirvr1m_2", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781305925/barber/photos/hombre/hombre_1781305924801_lq757gy_2_1000379197.jpg",
            "Peinado lateral con degradado bajo", "Frente lateral texturizado y transición baja.", setOf(FaceMorphology.OVAL, FaceMorphology.ROUND, FaceMorphology.SQUARE)),
        HaircutPhoto(22, "hombre_1781305927202_0jrcac1_3", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781305926/barber/photos/hombre/hombre_1781305926120_kwqw819_3_1000379198.jpg",
            "Quiff con raya lateral", "Altura frontal moderada y laterales con volumen.", setOf(FaceMorphology.OVAL, FaceMorphology.DIAMOND, FaceMorphology.TRIANGULAR, FaceMorphology.ROUND)),
        HaircutPhoto(23, "hombre_1781306095311_2rc01if_0", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781306095/barber/photos/hombre/hombre_1781306094182_6yts6r6_0_1000379205.jpg",
            "Corto uniforme con degradado", "Parte superior corta y contorno despejado.", setOf(FaceMorphology.OVAL, FaceMorphology.SQUARE)),
        HaircutPhoto(24, "hombre_1781306096805_83kavml_1", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781306095/barber/photos/hombre/hombre_1781306095451_sewatuo_1_1000379210.jpg",
            "Quiff corto con degradado alto", "Frente levantado y laterales muy cortos.", setOf(FaceMorphology.OVAL, FaceMorphology.ROUND, FaceMorphology.SQUARE)),
        HaircutPhoto(25, "hombre_1781306097660_p2fx2jx_2", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781306097/barber/photos/hombre/hombre_1781306096924_6zbcaka_2_1000379211.jpg",
            "Quiff lateral corto", "Volumen frontal dirigido hacia un lado; la barba es opcional.", setOf(FaceMorphology.OVAL, FaceMorphology.ROUND, FaceMorphology.SQUARE)),
        HaircutPhoto(26, "hombre_1781824357937_u8h3245_0", "https://res.cloudinary.com/drz8epbgr/image/upload/v1781824357/barber/photos/hombre/hombre_1781824356375_7mfuubt_0_1000384851.jpg",
            "Flequillo largo texturizado", "Capas hacia delante y al costado, con laterales conservados.", setOf(FaceMorphology.OVAL, FaceMorphology.DIAMOND, FaceMorphology.TRIANGULAR, FaceMorphology.RECTANGULAR)),
        HaircutPhoto(27, "recommendation_unsplash_S3GxGKyGPWM", "https://unsplash.com/photos/S3GxGKyGPWM",
            "Quiff con textura y taper", "Frente elevado y transiciones suaves en los laterales; la barba es opcional.", setOf(FaceMorphology.OVAL, FaceMorphology.ROUND, FaceMorphology.SQUARE),
            credit = "Ahmad Ebadi · Unsplash"),
    )

    fun forShape(shape: FaceMorphology): List<HaircutPhoto> =
        if (shape == FaceMorphology.UNKNOWN) emptyList()
        else photos.filter { shape in it.recommendedFor }

    fun reasonFor(shape: FaceMorphology): String = when (shape) {
        FaceMorphology.OVAL -> "Mantiene un equilibrio entre el largo del rostro y el volumen del cabello."
        FaceMorphology.ROUND -> "La altura y los laterales despejados aportan una silueta más alargada."
        FaceMorphology.SQUARE -> "La textura o un contorno limpio acompañan una mandíbula marcada."
        FaceMorphology.RECTANGULAR -> "La altura contenida o el flequillo ayudan a equilibrar un rostro alargado."
        FaceMorphology.DIAMOND -> "El movimiento lateral y los laterales conservados equilibran los pómulos."
        FaceMorphology.TRIANGULAR -> "El volumen superior y lateral equilibra una mandíbula ancha."
        FaceMorphology.HEART -> "El flequillo y un volumen moderado en los lados equilibran frente y mentón."
        FaceMorphology.UNKNOWN -> ""
    }
}
