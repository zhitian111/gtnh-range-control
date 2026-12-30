package rangecontrol;

import java.util.*;
import java.util.function.IntPredicate;

// Keep the original row indices throughout filtering, grouping and pagination.
// Only these indices travel back to the server, never the display positions.
final class DeviceList {
    static final class Group {
        final int kind,meta;
        final List<Integer> ids=new ArrayList<>();
        Group(Row row) { kind=row.kind; meta=row.meta; }
        int selected(BitSet selection) {
            int n=0;
            for (int id:ids) if (selection.get(id)) n++;
            return n;
        }
        void toggle(BitSet selection) {
            boolean on=selected(selection)!=ids.size();
            for (int id:ids) selection.set(id,on);
        }
    }
    static final class Entry {
        final Group group;
        final int id;
        Entry(Group g,int id) { group=g; this.id=id; }
        boolean header() { return id<0; }
        boolean nested() { return !header() && group.ids.size()>1; }
    }

    final List<Group> groups=new ArrayList<>();
    final List<Entry> entries=new ArrayList<>();
    final BitSet matches=new BitSet();
    private final Set<Integer> folded=new HashSet<>();

    void filter(List<Row> rows,IntPredicate include) {
        matches.clear();
        groups.clear();
        folded.clear();
        Map<Integer,Group> types=new HashMap<>();
        for(int i=0;i<rows.size();i++) {
            if (!include.test(i)) continue;
            matches.set(i);
            Row r=rows.get(i);
            types.computeIfAbsent(r.meta,k->new Group(r)).ids.add(i);
        }
        groups.addAll(types.values());
        groups.sort(Comparator.comparingInt((Group g)->g.kind)
            .thenComparingInt(g->-g.ids.size()).thenComparingInt(g->g.meta));
        for (Group g:groups) g.ids.sort(Comparator.comparingInt((Integer i)->rows.get(i).y)
            .thenComparingInt(i->rows.get(i).x).thenComparingInt(i->rows.get(i).z));
        rebuild();
    }
    boolean folded(Group g) { return folded.contains(g.meta); }
    int fold(Group g) {
        if (!folded.add(g.meta)) folded.remove(g.meta);
        rebuild();
        for(int i=0;i<entries.size();i++) if (entries.get(i).group==g) return i;
        return 0;
    }
    private void rebuild() {
        entries.clear();
        for(Group g:groups) {
            if(g.ids.size()>1) entries.add(new Entry(g,-1));
            if(!folded(g)) for(int id:g.ids) entries.add(new Entry(g,id));
        }
    }
}
