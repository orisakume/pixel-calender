package app.pixelcalender;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class MainActivity extends Activity {
    private static final int INK=0xfff4f3ff, MUTED=0xffccd4f4;
    private static final String[] VIEWS={"Day","Week","Month","Year"};
    private CalendarData data;
    private LocalDate selected=LocalDate.now();
    private LinearLayout body;
    private int mode=2, accent=0xffb9c7ff, halo=0xff5052a4;
    private String page="calendar";
    private Map<LocalDate,List<CalendarData.Holiday>> holidays;
    private Map<LocalDate,List<CalendarData.LinkedItem>> linked;
    private List<CalendarData.Entry> entries;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        data=new CalendarData(this);
        if (saved!=null) {
            selected=LocalDate.parse(saved.getString("day"));
            page=saved.getString("page");
            mode=saved.getInt("mode");
        } else {
            selected = launchDay(getIntent());
        }
        if (!data.prefs.contains("region")) page="welcome";
        getWindow().setStatusBarColor(android.graphics.Color.TRANSPARENT);
        getWindow().setNavigationBarColor(android.graphics.Color.TRANSPARENT);
        render();
    }

    private LocalDate launchDay(Intent intent) {
        String date = intent.getStringExtra("day");
        if (date != null) {
            try {
                LocalDate requested = LocalDate.parse(date);
                if (requested.getYear() >= 1 && requested.getYear() <= 9999) return requested;
            } catch (DateTimeException ignored) {
                // A malformed deep link should open the calendar normally.
            }
        }
        return LocalDate.now();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("day",selected.toString());
        state.putString("page",page);
        state.putInt("mode",mode);
    }

    @Override public void onBackPressed() {
        if (page.equals("settings")) { page="calendar"; render(); }
        else super.onBackPressed();
    }

    private int dp(float n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    private String t(String key) { return UiWords.get(data.locale(),key); }
    private String date(LocalDate day,String format) { return day.format(DateTimeFormatter.ofPattern(format,data.locale())); }

    private LinearLayout column() {
        LinearLayout layout=new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout row() {
        LinearLayout layout=new LinearLayout(this);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private TextView label(String text,int size,int color,boolean bold) {
        TextView v=new TextView(this);
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setIncludeFontPadding(false);
        if (bold) v.setTypeface(Typeface.create("sans-serif-medium",0));
        return v;
    }

    private void add(LinearLayout parent,View view,int top) {
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        params.topMargin=dp(top);
        parent.addView(view,params);
    }

    private void weight(LinearLayout parent,View view,int gap) {
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);
        params.setMarginStart(dp(gap));
        parent.addView(view,params);
    }

    private GradientDrawable glass(boolean selected,int radius) {
        GradientDrawable shape=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            selected?new int[]{accent,0xffe6ddff}:new int[]{0x37d6dfff,0x176e87cd,0x267e8bd2});
        shape.setCornerRadius(dp(radius));
        shape.setStroke(dp(1),selected?0xcaffffff:0x48d2d8ff);
        return shape;
    }

    private GradientDrawable selectedDateGlass(int radius) {
        int tint = accent & 0x00ffffff;
        GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0x72ffffff, 0x43ffffff, 0x20ffffff, tint | 0x45000000, tint | 0x70000000});

        shape.setCornerRadius(dp(radius));
        shape.setStroke(dp(1), 0xb5ecf2ff);
        return shape;
    }

    private TextView pill(String text,boolean active,Runnable action) {
        TextView v=label(text,14,active?0xff1e2240:INK,true);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(44));
        v.setPadding(dp(7),dp(3),dp(7),dp(3));
        v.setBackground(glass(active,24));
        v.setOnClickListener(view->action.run());
        v.setFocusable(true);
        return v;
    }

    private void palette() {
        accent=0xffb9c7ff;
        halo=0xff5052a4;
        LocalDate today=LocalDate.now();
        for (CalendarData.Holiday holiday:data.holidays(today.getYear()).getOrDefault(today,Collections.emptyList())) {
            switch(holiday.theme) {
                case "diwali": case "halloween": accent=0xffffc98c; halo=0xff99462d; return;
                case "holi": case "sakura": accent=0xffffb4df; halo=0xff943b8b; return;
                case "onam": case "harvest": accent=0xffffdf9f; halo=0xff6b702c; return;
                case "eid": accent=0xffa3f2d0; halo=0xff237262; return;
                case "durga": accent=0xffffb9a8; halo=0xff963e46; return;
                case "rath": accent=0xffffbf94; halo=0xff9d5935; return;
                case "bihu": accent=0xffd8eca2; halo=0xff486c38; return;
                case "moon": accent=0xffe7d6ff; halo=0xff54548e; return;
                case "lunar": accent=0xffffb4a8; halo=0xff9a3650; return;
                case "winter": accent=0xffb4e9ff; halo=0xff246785; return;
                case "india": accent=0xffffd5a1; halo=0xff426c54; return;
                default: break;
            }
        }
    }

    private void render() {
        LocalDate start=selected, end=selected;
        if (mode==1) {
            start=selected.minusDays(selected.getDayOfWeek().getValue()%7);
            end=start.plusDays(6);
        } else if (mode==2) {
            start=selected.withDayOfMonth(1);
            end=start.plusMonths(1).minusDays(1);
        } else if (mode==3) {
            start=selected.withDayOfYear(1);
            end=start.plusYears(1).minusDays(1);
        }
        holidays=new HashMap<>(data.holidays(start.getYear()));
        if (start.getYear()!=end.getYear()) holidays.putAll(data.holidays(end.getYear()));
        linked=page.equals("calendar")?data.linked(start,end):Collections.emptyMap();
        entries=data.entries();
        entries.sort(Comparator.comparing((CalendarData.Entry item)->!item.allDay).thenComparing(item->item.time));
        palette();

        FrameLayout root=new FrameLayout(this);
        root.addView(new View(this) {
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas) {
                float w=getWidth(), h=getHeight();
                if (w==0) return;
                paint.setShader(new LinearGradient(0,0,w,h,new int[]{0xff151930,0xff202745,0xff10172b},null,Shader.TileMode.CLAMP));
                canvas.drawRect(0,0,w,h,paint);
                orb(canvas,w*.86f,h*.15f,w*.83f,halo);
                orb(canvas,w*.10f,h*.63f,w*.85f,0xff393d7c);
                orb(canvas,w*.93f,h*.98f,w*.84f,0xff25526b);
            }
            void orb(Canvas c,float x,float y,float radius,int color) {
                paint.setShader(new RadialGradient(x,y,radius,color,color&0xffffff,Shader.TileMode.CLAMP));
                c.drawCircle(x,y,radius,paint);
            }
        },new FrameLayout.LayoutParams(-1,-1));
        ScrollView scroll=new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        root.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        body=column();
        scroll.addView(body);
        root.setOnApplyWindowInsetsListener((view,insets)->{
            android.graphics.Insets safe=android.os.Build.VERSION.SDK_INT>=30
                ?insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout())
                :android.graphics.Insets.of(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            body.setPadding(dp(17)+safe.left,dp(13)+safe.top,dp(17)+safe.right,dp(18)+safe.bottom);
            return insets;
        });
        setContentView(root);
        if (page.equals("welcome")) welcome();
        else if (page.equals("settings")) settings();
        else calendar(start);
    }

    private String welcomeRegion="IN";

    private void welcome() {
        ImageView image=new ImageView(this);
        image.setImageResource(R.drawable.calendar_icon);
        body.addView(image,dp(65),dp(65));
        add(body,label("Pixel Calender",35,INK,true),12);
        add(body,label(t("Choose your location"),23,INK,true),25);
        add(body,label(t("Choose a calendar to see local holidays and festivals."),15,MUTED,false),8);
        List<TextView> regionButtons = new ArrayList<>();
        for (int i = 0; i < CalendarData.REGIONS.length; i += 2) {
            LinearLayout line = row();
            for (int j = i; j < Math.min(i + 2, CalendarData.REGIONS.length); j++) {
                String code = CalendarData.CODES[j];
                TextView option = pill(CalendarData.REGIONS[j], code.equals(welcomeRegion), () -> {
                    welcomeRegion = code;
                    for (int index = 0; index < regionButtons.size(); index++) {
                        updatePillSelection(regionButtons.get(index), CalendarData.CODES[index].equals(code));
                    }
                });
                option.setSelected(code.equals(welcomeRegion));
                regionButtons.add(option);
                weight(line, option, j == i ? 0 : 7);
            }
            add(body, line, 8);
        }
        add(body,pill(t("Continue"),true,()->{
            data.prefs.edit().putString("region",welcomeRegion).apply();
            page="calendar";
            render();
            if (!notifications()) notificationPrompt();
        }),14);
        add(body,pill(t("Language")+"  \u00b7  "+language(),false,this::chooseLanguage),8);
    }

    private void calendar(LocalDate start) {
        LinearLayout heading=row(), title=column();
        add(title,label("Pixel Calender",26,INK,true),0);
        add(title,label(data.region(),13,MUTED,false),5);
        weight(heading,title,0);
        heading.addView(pill(t("Today"),false,()->{selected=LocalDate.now();render();}));
        TextView gear=pill("\u2699",false,()->{page="settings";render();});
        gear.setTextSize(21);
        gear.setContentDescription(t("Settings"));
        LinearLayout.LayoutParams gearSize=new LinearLayout.LayoutParams(dp(45),dp(44));
        gearSize.setMarginStart(dp(7));
        heading.addView(gear,gearSize);
        add(body,heading,2);

        LinearLayout tabs=row();
        for (int i=0;i<VIEWS.length;i++) {
            final int index=i;
            TextView tab=pill(t(VIEWS[i]),mode==i,()->{mode=index;render();});
            tab.setSelected(mode==i);
            weight(tabs,tab,i==0?0:6);
        }
        add(body,tabs,17);
        LinearLayout board=mode==2?new SwipeMonth():column(), period=row();
        board.setBackground(glass(false,30));
        board.setPadding(dp(10),dp(10),dp(10),dp(12));
        TextView back=pill("\u2039",false,()->navigate(-1)), next=pill("\u203a",false,()->navigate(1));
        back.setContentDescription(t("Previous"));
        next.setContentDescription(t("Next"));
        period.addView(back,dp(44),dp(44));
        String caption=mode==3?date(selected,"yyyy"):mode==0?date(selected,"EEE, MMM d"):mode==1
            ?date(start,"MMM d")+" \u2013 "+date(start.plusDays(6),"MMM d"):date(selected,"LLLL yyyy");
        TextView month=pill(caption,false,this::chooseYear);
        month.setTextSize(19);
        month.setContentDescription(caption + ", " + t("Go to year"));
        LinearLayout.LayoutParams captionParams = new LinearLayout.LayoutParams(0, -2, 1);
        captionParams.setMarginStart(dp(6));
        captionParams.setMarginEnd(dp(6));
        period.addView(month, captionParams);
        period.addView(next,dp(44),dp(44));
        add(board,period,0);
        if (mode==0) {
            TextView number=label(date(selected,"dd"),74,accent,true);
            number.setGravity(Gravity.CENTER);
            add(board,number,9);
        }
        if (mode==1) grid(board,start,1,selected,false);
        if (mode==2) monthGrid(board,start,false);
        if (mode==3) yearGrid(board);
        add(body,board,14);

        LinearLayout bar=row();
        weight(bar,label(mode==1?t("Agenda"):date(selected,"EEEE, MMM d"),19,INK,true),0);
        bar.addView(pill("\uff0b "+t("Add event"),true,()->editor(null)));
        add(body,bar,16);
        if (mode==1) {
            for (int i=0;i<7;i++) {
                LocalDate day=start.plusDays(i);
                if (day.equals(selected)||hasItems(day)) {
                    add(body,label(date(day,"EEE, MMM d"),14,accent,true),10);
                    agenda(day);
                }
            }
        } else agenda(selected);
    }

    private final class SwipeMonth extends LinearLayout {
        private final int touchSlop = ViewConfiguration.get(MainActivity.this).getScaledTouchSlop();
        private float startX;
        private float startY;
        private boolean horizontal;

        SwipeMonth() {
            super(MainActivity.this);
            setOrientation(VERTICAL);
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                startX = event.getX();
                startY = event.getY();
                horizontal = false;
            } else if (event.getActionMasked() == MotionEvent.ACTION_MOVE && isHorizontal(event)) {
                horizontal = true;
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
            return super.onInterceptTouchEvent(event);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!horizontal && isHorizontal(event)) {
                        horizontal = true;
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    float distance = event.getX() - startX;
                    boolean changeMonth = horizontal && Math.abs(distance) >= dp(48);
                    releaseGesture();
                    if (changeMonth) navigate(distance < 0 ? 1 : -1);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    releaseGesture();
                    return true;
                default:
                    return super.onTouchEvent(event);
            }
        }

        private boolean isHorizontal(MotionEvent event) {
            float dx = Math.abs(event.getX() - startX);
            float dy = Math.abs(event.getY() - startY);
            return dx > touchSlop && dx > dy * 1.4f;
        }

        private void releaseGesture() {
            horizontal = false;
            getParent().requestDisallowInterceptTouchEvent(false);
        }
    }

    private void chooseYear() {
        LinearLayout panel = column();
        panel.setPadding(dp(18), dp(12), dp(18), dp(8));
        EditText year = new EditText(this);
        year.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        year.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4)});
        year.setText(String.format(data.locale(), "%d", selected.getYear()));
        year.setSelectAllOnFocus(true);
        year.setContentDescription(t("Year"));
        year.setTextColor(INK);
        year.setTextSize(27);
        year.setGravity(Gravity.CENTER);
        year.setMinHeight(dp(58));
        year.setBackground(glass(false, 22));
        year.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        add(panel, year, 0);

        AlertDialog dialog = glassDialog().setTitle(t("Go to year")).setView(panel)
            .setNegativeButton(t("Cancel"), null).setPositiveButton(t("Go"), null).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        year.requestFocus();
        dialog.show();
        Runnable jump = () -> {
            int target = readNumber(year);
            if (target < 1 || target > 9999) {
                year.setError("1–9999");
                return;
            }
            selected = selected.withYear(target);
            dialog.dismiss();
            render();
        };
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> jump.run());
        year.setOnEditorActionListener((view, action, event) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_GO) return false;
            jump.run();
            return true;
        });
    }

    private void navigate(int n) {
        LocalDate next;
        switch (mode) {
            case 0: next=selected.plusDays(n); break;
            case 1: next=selected.plusWeeks(n); break;
            case 2: next=selected.plusMonths(n); break;
            default: next=selected.plusYears(n);
        }
        if (next.getYear() >= 1 && next.getYear() <= 9999) {
            selected = next;
            render();
        }
    }

    private void monthGrid(LinearLayout panel,LocalDate month,boolean tiny) {
        int leading=month.getDayOfWeek().getValue()%7;
        grid(panel,month.minusDays(leading),tiny?6:(leading+month.lengthOfMonth()+6)/7,month,tiny);
    }

    private void grid(LinearLayout panel,LocalDate start,int weeks,LocalDate month,boolean tiny) {
        LinearLayout headings=row();
        for (int i=0;i<7;i++) {
            TextView name=label(date(start.plusDays(i),tiny?"EEEEE":"EEE"),tiny?8:11,MUTED,true);
            name.setGravity(Gravity.CENTER);
            weight(headings,name,0);
        }
        add(panel,headings,tiny?4:13);
        for (int week=0;week<weeks;week++) {
            LinearLayout line=row();
            for (int i=0;i<7;i++) {
                LocalDate day=start.plusDays(week*7L+i);
                boolean current=mode==1||month.getMonth()==day.getMonth();
                LinearLayout cell=column();
                cell.setGravity(Gravity.CENTER);
                boolean active=day.equals(selected);
                if (active) cell.setBackground(selectedDateGlass(tiny ? 8 : 19));
                else if (day.equals(LocalDate.now())) cell.setBackground(glass(false, tiny ? 8 : 19));
                TextView number=label(tiny&&!current?"":String.valueOf(day.getDayOfMonth()),tiny?9:15,
                    active||current?INK:0xffa1accd,true);
                number.setGravity(Gravity.CENTER);
                cell.addView(number,-1,dp(tiny?12:22));
                View dot=new View(this);
                if ((!tiny||current)&&hasItems(day)) {
                    GradientDrawable mark=new GradientDrawable();
                    mark.setShape(GradientDrawable.OVAL);
                    mark.setColor(holidays.containsKey(day)?0xffffcc98:accent);
                    dot.setBackground(mark);
                }
                cell.addView(dot,dp(tiny?2:4),dp(tiny?2:4));
                LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,dp(tiny?15:41),1);
                if (!tiny) { params.leftMargin=dp(1); params.rightMargin=dp(1); }
                line.addView(cell,params);
                if (!tiny||current) {
                    cell.setContentDescription(date(day,"EEEE, MMMM d, yyyy"));
                    cell.setSelected(active);
                    cell.setFocusable(true);
                    cell.setOnClickListener(v -> {
                        if (day.getYear() < 1 || day.getYear() > 9999) return;
                        selected = day;
                        if (tiny) mode = 2;
                        render();
                    });
                }
            }
            add(panel,line,tiny?0:2);
        }
    }

    private void yearGrid(LinearLayout board) {
        for (int start=1;start<=12;start+=2) {
            LinearLayout line=row();
            for (int i=start;i<start+2;i++) {
                LocalDate first=LocalDate.of(selected.getYear(),i,1);
                LinearLayout tile=column();
                tile.setPadding(dp(5),dp(8),dp(5),dp(5));
                tile.setBackground(glass(false,18));
                TextView name=label(date(first,"LLLL"),13,accent,true);
                name.setOnClickListener(v->{selected=first;mode=2;render();});
                add(tile,name,0);
                monthGrid(tile,first,true);
                weight(line,tile,i==start?0:7);
            }
            add(board,line,7);
        }
    }

    private boolean hasItems(LocalDate day) {
        if (holidays.containsKey(day)||linked.containsKey(day)) return true;
        for (CalendarData.Entry entry:entries) if(entry.occurs(day)) return true;
        return false;
    }

    private void item(String mark,String title,String subtitle,Runnable action) {
        LinearLayout line=row(), text=column();
        line.setBackground(glass(false,23));
        line.setPadding(dp(10),dp(9),dp(12),dp(9));
        TextView icon=label(mark,19,accent,true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(glass(false,18));
        line.addView(icon,dp(38),dp(38));
        add(text,label(title,16,INK,true),0);
        if (!subtitle.isEmpty()) add(text,label(subtitle,12,MUTED,false),4);
        weight(line,text,10);
        if (action!=null) {
            line.addView(label("\u203a",23,MUTED,false));
            line.setOnClickListener(v->action.run());
            line.setFocusable(true);
        }
        add(body,line,7);
    }

    private void agenda(LocalDate day) {
        for (CalendarData.Holiday holiday:holidays.getOrDefault(day,Collections.emptyList())) {
            item("\u2726",t(holiday.name),t("Holiday"),()->detail(t(holiday.name),t("Holiday"),day));
        }
        for (CalendarData.Entry entry:entries) if (entry.occurs(day)) {
            String meta=entry.allDay?t("All day"):data.time(entry.time);
            if (entry.allDay&&entry.reminder) meta+="  \u00b7  "+data.time(entry.time);
            if (entry.reminder) meta+="  \u00b7  "+t("Reminder");
            if (entry.repeat>0) meta+="  \u00b7  "+t(CalendarData.REPEAT[entry.repeat]);
            if (entry.birthday) meta = t("Birthday") + "  \u00b7  " + meta;
            item(entry.birthday ? "\u2726" : entry.reminder ? "\u25f7" : "\u25c7", entry.title, meta, () -> editor(entry));
        }
        for (CalendarData.LinkedItem linkedItem:linked.getOrDefault(day,Collections.emptyList())) {
            String title=linkedItem.title==null?t("Calendar"):linkedItem.title;
            String meta=linkedItem.birthday?t("Birthday"):t("Google Calendar")+"  \u00b7  "+(linkedItem.time==null?t("All day"):data.time(linkedItem.time));
            if (linkedItem.birthday) {
                boolean saved = entries.stream().anyMatch(entry -> entry.birthday && entry.occurs(day) && entry.title.equalsIgnoreCase(title));
                if (!saved) item("\u2726", title, meta, () -> editor(null, title, day));
            } else item("\u25c7", title, meta, () -> detail(title, meta, day));
        }
        if (!hasItems(day)) item("\u25cb",t("Nothing scheduled"),"",null);
    }

    private void detail(String title,String meta,LocalDate day) {
        glassDialog().setTitle(title).setMessage(meta+"\n"+date(day,"EEEE, MMMM d, yyyy"))
            .setPositiveButton(android.R.string.ok,null).show();
    }

    private String language() {
        return CalendarData.LANGS[Arrays.asList(CalendarData.TAGS).indexOf(data.locale().getLanguage())];
    }

    private void chooseLanguage() {
        glassDialog().setTitle(t("Language")).setSingleChoiceItems(CalendarData.LANGS,
            Arrays.asList(CalendarData.TAGS).indexOf(data.locale().getLanguage()),(dialog,index)->{
                data.prefs.edit().putString("language",CalendarData.TAGS[index]).apply();
                AgendaWidget.refresh(this);
                dialog.dismiss();
                render();
            }).setNegativeButton(t("Cancel"),null).show();
    }

    private void settings() {
        LinearLayout header=row();
        TextView back=pill("\u2039",false,()->{page="calendar";render();});
        back.setContentDescription(t("Back"));
        header.addView(back,dp(44),dp(44));
        weight(header,label(t("Settings"),29,INK,true),12);
        add(body,header,4);
        item("\u2316",t("Location"),data.region(),()->glassDialog().setTitle(t("Location"))
            .setSingleChoiceItems(CalendarData.REGIONS,Arrays.asList(CalendarData.CODES).indexOf(data.code()),(dialog,index)->{
                data.prefs.edit().putString("region",CalendarData.CODES[index]).apply();
                AgendaWidget.refresh(this);
                dialog.dismiss();
                render();
            }).setNegativeButton(t("Cancel"),null).show());
        item("\u25ce",t("Language"),language(),this::chooseLanguage);
        item("\u25f7",t("Notifications"),t(notifications()?"On":"Off"),this::notificationPrompt);
        integration("\u25c7","google","Google Calendar","Read events already synced to this phone.",Manifest.permission.READ_CALENDAR,2);
        integration("\u2726","contacts","Contact birthdays","Show birthdays from this phone\u2019s contacts.",Manifest.permission.READ_CONTACTS,3);
    }

    private void integration(String icon,String key,String title,String detail,String permission,int request) {
        boolean enabled=data.prefs.getBoolean(key,false)&&data.allowed(permission);
        item(icon,t(title),t(enabled?"On":"Off")+"  \u00b7  "+t(detail),()->{
            if (enabled) setIntegration(key,false);
            else glassDialog().setTitle(t(title)).setMessage(t(detail)).setNegativeButton(t("Not now"),null)
                .setPositiveButton(t("Allow"),(dialog,which)->{
                    if (data.allowed(permission)) setIntegration(key,true);
                    else requestPermissions(new String[]{permission},request);
                }).show();
        });
    }

    private void setIntegration(String key,boolean enabled) {
        data.prefs.edit().putBoolean(key,enabled).apply();
        AgendaWidget.refresh(this);
        render();
    }

    private boolean notifications() { return getSystemService(NotificationManager.class).areNotificationsEnabled(); }

    private void notificationPrompt() {
        glassDialog().setTitle(t("Allow notifications?"))
            .setMessage(t("Notifications deliver reminders at the time you pick. If you skip this, your calendar and events will still work, but reminder alerts will be off."))
            .setNegativeButton(t("Not now"),null).setPositiveButton(t("Allow"),(dialog,which)->{
                if (!notifications()&&android.os.Build.VERSION.SDK_INT>=33&&
                    (!data.prefs.getBoolean("notificationsAsked",false)||shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))) {
                    data.prefs.edit().putBoolean("notificationsAsked",true).apply();
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},1);
                } else startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
            }).show();
    }

    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] result) {
        super.onRequestPermissionsResult(request,permissions,result);
        boolean granted=result.length>0&&result[0]==android.content.pm.PackageManager.PERMISSION_GRANTED;
        if(request==2) setIntegration("google",granted);
        else if(request==3) setIntegration("contacts",granted);
        else render();
    }

    private void editor(CalendarData.Entry old) {
        editor(old, null, selected);
    }

    private void editor(CalendarData.Entry old, String contactName, LocalDate initialDay) {
        boolean fromContact = contactName != null;
        LocalDate[] day={old==null?initialDay:old.day};
        LocalTime now = LocalTime.now();
        LocalTime suggested = now.plusHours(1).truncatedTo(java.time.temporal.ChronoUnit.HOURS);
        if (initialDay.equals(LocalDate.now()) && suggested.isBefore(now)) suggested = LocalTime.of(23, 59);
        LocalTime[] time = {old != null ? old.time : fromContact ? LocalTime.of(9, 0) : suggested};
        int[] repeat={old==null?0:old.repeat};
        int[] alerts = {old == null || old.alerts == 0 ? CalendarData.AT_TIME : old.alerts};
        LinearLayout fields=column();
        fields.setPadding(dp(16),dp(6),dp(16),dp(15));
        EditText title=input("Title",old==null?(fromContact?contactName:""):old.title,true);
        EditText notes=input("Notes",old==null?"":old.note,false);
        add(fields,title,0);
        add(fields,notes,5);
        Switch birthday = toggle("Birthday", fromContact || (old != null && old.birthday));
        add(fields, birthday, 5);
        Switch allDay=toggle("All day",old!=null&&old.allDay);
        Switch reminder=toggle("Send a notification",old!=null&&old.reminder);
        add(fields,allDay,4);

        LinearLayout when=row();
        TextView dateButton=pill(date(day[0],"EEE, MMM d, yyyy"),false,()->{});
        dateButton.setOnClickListener(v->new DatePickerDialog(this,R.style.GlassDialog,(picker,year,month,dayOfMonth)->{
            day[0]=LocalDate.of(year,month+1,dayOfMonth);
            dateButton.setText(date(day[0],"EEE, MMM d, yyyy"));
        },day[0].getYear(),day[0].getMonthValue()-1,day[0].getDayOfMonth()).show());
        TextView timeButton=pill(data.time(time[0]),false,()->{});
        timeButton.setOnClickListener(v -> pickTime(time[0], value -> { time[0] = value; timeButton.setText(data.time(value)); }));
        weight(when,dateButton,0);
        LinearLayout.LayoutParams timeParams=new LinearLayout.LayoutParams(-2,-2);
        timeParams.setMarginStart(dp(8));
        when.addView(timeButton,timeParams);
        add(fields,when,6);
        add(fields,reminder,6);
        TextView alertButton = pill(alertSummary(alerts[0]), false, () -> {});
        alertButton.setOnClickListener(view -> chooseAlerts(alerts, alertButton));
        add(fields, alertButton, 5);
        TextView repeatButton=pill(t("Repeat")+"  \u00b7  "+t(CalendarData.REPEAT[repeat[0]]),false,()->{});
        repeatButton.setOnClickListener(v->glassDialog().setTitle(t("Repeat"))
            .setSingleChoiceItems(Arrays.stream(CalendarData.REPEAT).map(this::t).toArray(String[]::new),repeat[0],(dialog,which)->{
                repeat[0]=which;
                repeatButton.setText(t("Repeat")+"  \u00b7  "+t(CalendarData.REPEAT[which]));
                dialog.dismiss();
            }).setNegativeButton(t("Cancel"),null).show());
        add(fields,repeatButton,5);
        Runnable updateFields = () -> {
            boolean birthdayMode = birthday.isChecked();
            boolean hasReminder = reminder.isChecked();
            allDay.setVisibility(birthdayMode ? View.GONE : View.VISIBLE);
            repeatButton.setVisibility(birthdayMode ? View.GONE : View.VISIBLE);
            alertButton.setVisibility(hasReminder ? View.VISIBLE : View.GONE);
            timeButton.setVisibility((birthdayMode || allDay.isChecked()) && !hasReminder ? View.GONE : View.VISIBLE);
        };
        birthday.setOnCheckedChangeListener((button, checked) -> updateFields.run());
        allDay.setOnCheckedChangeListener((button, checked) -> updateFields.run());
        reminder.setOnCheckedChangeListener((button, checked) -> updateFields.run());
        updateFields.run();

        ScrollView scroll=new ScrollView(this);
        scroll.addView(fields);
        AlertDialog.Builder builder=glassDialog()
            .setTitle(t(fromContact ? "Birthday" : old==null?"New event":"Edit event")).setView(scroll).setPositiveButton(t("Save"),null)
            .setNegativeButton(t("Cancel"),null);
        if (old!=null) builder.setNeutralButton(t("Delete"),(dialog,which)->glassDialog()
            .setTitle(t("Delete event?")).setMessage(t("This removes every occurrence and its notification."))
            .setNegativeButton(t("Cancel"),null).setPositiveButton(t("Delete"),(confirm,option)->{
                if (data.change(old,true)) render(); else saveError();
            }).show());
        AlertDialog dialog=builder.create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String name=title.getText().toString().trim();
            if (name.isEmpty()) { title.setError(t("Title"));return; }
            CalendarData.Entry entry=new CalendarData.Entry(old==null?UUID.randomUUID().toString():old.id,
                name, notes.getText().toString().trim(), day[0], time[0], birthday.isChecked() ? 4 : repeat[0],
                reminder.isChecked() ? alerts[0] : 0, birthday.isChecked() || allDay.isChecked(), birthday.isChecked());
            if (entry.reminder&&entry.next(System.currentTimeMillis())<0&&
                (old==null||!old.reminder||!old.day.equals(entry.day)||!old.time.equals(entry.time)||old.alerts!=entry.alerts||old.repeat!=entry.repeat)) {
                glassDialog().setTitle(t("Past reminder")).setMessage(t("Choose a future reminder time."))
                    .setPositiveButton(android.R.string.ok,null).show();
                return;
            }
            if (!data.change(entry,false)) { saveError();return; }
            if (old==null||!old.day.equals(entry.day)) selected=entry.day;
            dialog.dismiss();
            render();
            if (entry.reminder&&!notifications()) notificationPrompt();
        });
    }

    private static final String[] ALERT_LABELS = {"At the selected time", "10 minutes before", "30 minutes before",
        "1 hour before", "1 day before", "1 week before"};

    private String alertSummary(int mask) {
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < ALERT_LABELS.length; i++) if ((mask & (1 << i)) != 0) labels.add(t(ALERT_LABELS[i]));
        return String.join(" · ", labels);
    }

    private void chooseAlerts(int[] selectedAlerts, TextView button) {
        boolean[] checked = new boolean[ALERT_LABELS.length];
        String[] labels = new String[ALERT_LABELS.length];
        for (int i = 0; i < labels.length; i++) {
            checked[i] = (selectedAlerts[0] & (1 << i)) != 0;
            labels[i] = t(ALERT_LABELS[i]);
        }
        AlertDialog dialog = glassDialog().setTitle(t("Reminder alerts")).setMultiChoiceItems(labels, checked,
                (view, index, value) -> checked[index] = value)
            .setNegativeButton(t("Cancel"), null).setPositiveButton(t("Save"), null).create();
        dialog.show();
        Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        save.setEnabled(selectedAlerts[0] != 0);
        dialog.getListView().setOnItemClickListener((list, view, index, id) -> {
            checked[index] = dialog.getListView().isItemChecked(index);
            boolean any = false;
            for (boolean value : checked) any |= value;
            save.setEnabled(any);
        });
        save.setOnClickListener(view -> {
            int mask = 0;
            for (int i = 0; i < checked.length; i++) if (checked[i]) mask |= 1 << i;
            if (mask == 0) return;
            selectedAlerts[0] = mask;
            button.setText(alertSummary(mask));
            dialog.dismiss();
        });
    }

    private void pickTime(LocalTime initial, java.util.function.Consumer<LocalTime> onSave) {
        LinearLayout panel = column();
        panel.setPadding(dp(18), dp(15), dp(18), dp(12));
        panel.setFocusableInTouchMode(true);

        LinearLayout clock = row();
        EditText hour = timeField(initial.getHour() % 12 == 0 ? 12 : initial.getHour() % 12, "Hour");
        EditText minute = timeField(initial.getMinute(), "Minute");
        weight(clock, timeTile(hour, "Hour"), 0);
        TextView separator = label(":", 34, accent, true);
        separator.setGravity(Gravity.CENTER);
        clock.addView(separator, dp(24), dp(60));
        weight(clock, timeTile(minute, "Minute"), 0);
        add(panel, clock, 0);

        boolean[] afternoon = {initial.getHour() >= 12};
        LinearLayout periods = row();
        String[] markers = new java.text.DateFormatSymbols(data.locale()).getAmPmStrings();
        TextView am = pill(markers[0], !afternoon[0], () -> {});
        TextView pm = pill(markers[1], afternoon[0], () -> {});
        View.OnClickListener choosePeriod = view -> {
            afternoon[0] = view == pm;
            updatePillSelection(am, !afternoon[0]);
            updatePillSelection(pm, afternoon[0]);
        };
        am.setOnClickListener(choosePeriod);
        pm.setOnClickListener(choosePeriod);
        updatePillSelection(am, !afternoon[0]);
        updatePillSelection(pm, afternoon[0]);
        weight(periods, am, 0);
        weight(periods, pm, 8);
        add(panel, periods, 14);

        AlertDialog dialog = glassDialog().setTitle(t("Set time")).setView(panel)
            .setNegativeButton(t("Cancel"), null).setPositiveButton(t("Save"), null).create();
        panel.requestFocus();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            int hours = readNumber(hour);
            int minutes = readNumber(minute);
            if (hours < 1 || hours > 12) {
                hour.setError("1–12");
                hour.requestFocus();
                return;
            }
            if (minutes < 0 || minutes > 59) {
                minute.setError("00–59");
                minute.requestFocus();
                return;
            }
            onSave.accept(LocalTime.of(hours % 12 + (afternoon[0] ? 12 : 0), minutes));
            dialog.dismiss();
        });
    }

    private LinearLayout timeTile(EditText field, String name) {
        LinearLayout tile = column();
        tile.setBackground(glass(false, 22));
        tile.setPadding(dp(5), dp(5), dp(5), dp(10));
        tile.addView(field, -1, dp(62));
        TextView caption = label(t(name), 13, MUTED, true);
        caption.setGravity(Gravity.CENTER);
        add(tile, caption, 0);
        return tile;
    }

    private EditText timeField(int value, String name) {
        EditText field = new EditText(this);
        field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2)});
        field.setText(String.format(data.locale(), "%02d", value));
        field.setTextColor(INK);
        field.setTextSize(35);
        field.setGravity(Gravity.CENTER);
        field.setPadding(0, 0, 0, 0);
        field.setBackgroundColor(Color.TRANSPARENT);
        field.setSelectAllOnFocus(true);
        field.setContentDescription(t(name));
        return field;
    }

    private int readNumber(EditText field) {
        String value = field.getText().toString();
        return value.isEmpty() ? -1 : Integer.parseInt(value);
    }

    private void updatePillSelection(TextView button, boolean active) {
        button.setSelected(active);
        button.setBackground(glass(active, 24));
        button.setTextColor(active ? 0xff1e2240 : INK);
    }

    private AlertDialog.Builder glassDialog() {
        return new AlertDialog.Builder(this,R.style.GlassDialog);
    }

    private void saveError() {
        Toast.makeText(this,t("Could not save your changes."),Toast.LENGTH_SHORT).show();
    }

    private EditText input(String key,String value,boolean single) {
        EditText edit=new EditText(this);
        edit.setTextColor(INK);
        edit.setHintTextColor(MUTED);
        edit.setHint(t(key));
        edit.setSingleLine(single);
        edit.setText(value);
        edit.setTextSize(16);
        return edit;
    }

    private Switch toggle(String key,boolean checked) {
        Switch view=new Switch(this);
        view.setText(t(key));
        view.setTextColor(INK);
        view.setMinHeight(dp(45));
        view.setChecked(checked);
        return view;
    }
}