package vn.aicf.mobile.ui.common;

import android.graphics.Color;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import vn.aicf.mobile.R;

// 1 dòng trong danh sách (item_row / item_tile / item_product): set chữ theo kiểu nối chuỗi row.title(..).sub(..)
public class Row extends RecyclerView.ViewHolder {

    private final MaterialCardView card;
    private final TextView title;
    private final TextView sub;
    private final TextView sub2;
    private final TextView pill;
    private final TextView right;
    private final TextView icon;
    private final ImageView image;
    private final LinearLayout actions;

    public Row(@NonNull View v) {
        super(v);
        card = v.findViewById(R.id.card);
        title = v.findViewById(R.id.title);
        sub = v.findViewById(R.id.sub);
        sub2 = v.findViewById(R.id.sub2);
        pill = v.findViewById(R.id.pill);
        right = v.findViewById(R.id.right);
        icon = v.findViewById(R.id.icon);
        image = v.findViewById(R.id.image);
        actions = v.findViewById(R.id.actions);
    }

    Row reset() {
        card.setOnClickListener(null);
        card.setClickable(false);
        card.setCardBackgroundColor(Color.WHITE);
        card.setAlpha(1f);
        title.setTextColor(itemView.getContext().getColor(R.color.text));
        for (View v : new View[]{sub, sub2, pill, right, icon, image, actions}) {
            hide(v);
        }
        if (actions != null) {
            actions.removeAllViews();
        }
        return this;
    }

    public Row title(String text) {
        title.setText(text);
        return this;
    }

    public Row titleColor(String kind) {
        title.setTextColor(Ui.color(itemView.getContext(), kind));
        return this;
    }

    public Row sub(String text) {
        return set(sub, text);
    }

    public Row sub2(String text) {
        return set(sub2, text);
    }

    public Row right(String text) {
        return set(right, text);
    }

    public Row pill(String text, String kind) {
        if (pill != null) {
            Ui.pill(pill, text, kind);
        }
        return this;
    }

    public Row rightPill(String text, String kind) {
        if (right != null) {
            Ui.pill(right, text, kind);
        }
        return this;
    }

    public Row icon(String emoji) {
        return set(icon, emoji);
    }

    public Row image(String url) {
        image.setVisibility(View.VISIBLE);
        image.setScaleType(ImageView.ScaleType.CENTER);
        if (url == null || url.isEmpty()) {
            Glide.with(image).clear(image);
            image.setImageResource(android.R.drawable.ic_menu_gallery);
        } else {
            Glide.with(image).load(Fmt.mediaUrl(url)).centerCrop().placeholder(android.R.drawable.ic_menu_gallery).into(image);
        }
        return this;
    }

    public Row button(String text, View.OnClickListener onClick) {
        MaterialButton b = new MaterialButton(itemView.getContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(onClick);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(Ui.dp(itemView.getContext(), 8));
        actions.addView(b, lp);
        actions.setVisibility(View.VISIBLE);
        return this;
    }

    public Row click(Runnable onClick) {
        card.setOnClickListener(v -> onClick.run());
        return this;
    }

    public Row color(String kind) {
        int c = Ui.color(itemView.getContext(), kind);
        card.setCardBackgroundColor(androidx.core.graphics.ColorUtils.blendARGB(Color.WHITE, c, 0.14f));
        return this;
    }

    public Row dim() {
        card.setAlpha(0.55f);
        return this;
    }

    private Row set(TextView v, String text) {
        if (v == null) {
            return this;
        }
        v.setText(text);
        v.setVisibility(text == null || text.isEmpty() ? View.GONE : View.VISIBLE);
        return this;
    }

    private static void hide(View v) {
        if (v != null) {
            v.setVisibility(View.GONE);
        }
    }
}
