package com.kdt.mcgui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.Gravity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.kdt.pojavlaunch.R;

import fr.spse.extended_view.ExtendedButton;

/** Aizram home-screen tile: centered text, icon above or beside it, sized consistently. */
public class AzTileButton extends ExtendedButton {
    public AzTileButton(@NonNull Context context) { super(context); setup(); }
    public AzTileButton(@NonNull Context context, @Nullable AttributeSet attrs) { super(context, attrs); setup(); }

    private void setup() {
        setGravity(Gravity.CENTER);
        int icon = getResources().getDimensionPixelSize(R.dimen._26sdp);
        int[] sizes = getExtendedViewData().getSizeCompounds();
        for (int i = 0; i < sizes.length; i++) sizes[i] = icon;
        getExtendedViewData().setSizeCompounds(sizes);
        postProcessDrawables();
    }
}
