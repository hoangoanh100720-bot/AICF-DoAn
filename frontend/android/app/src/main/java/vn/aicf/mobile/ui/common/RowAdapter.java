package vn.aicf.mobile.ui.common;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

import vn.aicf.mobile.R;

public class RowAdapter<T> extends RecyclerView.Adapter<Row> {

    public interface Binder<T> {
        void bind(Row row, T item);
    }

    private final int layout;
    private final Binder<T> binder;
    private final List<T> items = new ArrayList<>();

    public RowAdapter(Binder<T> binder) {
        this(R.layout.item_row, binder);
    }

    public RowAdapter(int layout, Binder<T> binder) {
        this.layout = layout;
        this.binder = binder;
    }

    public void show(List<T> list) {
        items.clear();
        if (list != null) {
            items.addAll(list);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Row onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Row(LayoutInflater.from(parent.getContext()).inflate(layout, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Row row, int position) {
        binder.bind(row.reset(), items.get(position));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }
}
