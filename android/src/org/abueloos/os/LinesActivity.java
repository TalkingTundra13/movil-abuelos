package org.abueloos.os;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import static org.abueloos.os.Lines.*;

public final class LinesActivity extends Activity {
    private String editing,owner;
    private boolean settings;
    @Override public void onBackPressed(){if(settings){settings=false;render();}else finish();}
    private LinearLayout box;
    private static final int BLUE=0xff174776,GREEN=0xff006557,INK=0xff112d42;
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        owner=getIntent().getStringExtra("owner");if(owner==null)owner=owner(this);if(b!=null)editing=b.getString("edit");
    }
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putString("edit",editing);}
    @Override protected void onResume(){super.onResume();CallBell.front=new java.lang.ref.WeakReference<>(this);render();}
    @Override protected void onPause(){if(CallBell.front.get()==this)CallBell.front.clear();super.onPause();}
    void render(){
        ScrollView scroll=new ScrollView(this);
        scroll.setBackgroundColor(0xfff2f7fa);
        box=new LinearLayout(this);box.setOrientation(1);int p=dp(this,16);
        box.setPadding(p,p,p,p);
        scroll.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        scroll.addView(box);setContentView(scroll);
        TextView title=text(this,"Videollamadas",28,INK);title.setTypeface(Typeface.DEFAULT_BOLD);box.addView(title);
        boolean ready=!scope(this,owner).isEmpty();
        if(!ready)note(ELDER?"Abre Familia manteniendo pulsada la fecha. Conecta la nube y vincula los dos móviles.":"En Teléfono abre Apps de su móvil y vincula el código de la persona mayor. Después podrás crear tu clave de vídeo.");
        if(!settings){
            if(ready)box.addView(button(this,"Añadir familiar",GREEN,this::add));
            TextView edit=button(this,"Fotos, nombres y ajustes",0xffdbe8f0,()->{settings=true;render();});
            edit.setTextColor(INK);box.addView(edit);
        }
        int count=0;
        for(Line l:all(this))if(l.owner.equals(owner)){
            count++;
            TextView target=face(this,l);
            if(settings){
                target.setText("Editar · "+l.name);target.setContentDescription("Editar "+l.name);
                target.setOnClickListener(v->manage(l));
            }else target.setText("Videollamar a "+l.name);
            box.addView(target);
            if(!ELDER)HelpDesk.inbox(this,box,l);
        }
        if(count>0&&!settings)note("Toca el nombre o la foto para llamar.");
        java.util.List<Line> active=all(this);
        if(!settings)for(AbueloStore.ContactItem c:AbueloStore.contacts(this)){
            if(c.phone.trim().isEmpty()||active.stream().anyMatch(l->l.matches(c)))continue;
            TextView phone=button(this,"Llamar por teléfono a "+c.name,BLUE,()->{
                for(AbueloStore.ContactItem now:AbueloStore.contacts(this))
                    if(c.id.equals(now.id)&&c.phone.equals(now.phone)){
                        if(!CallBell.busy()&&!StatusCenter.isInCall(this))TelecomHelper.placeDirectCall(this,c.phone);
                        return;
                    }
                render();
            });
            phone.setCompoundDrawables(Ui.avatarDrawableForName(this,c.name,c.photoPath,c.initials(),c.colorHex,58),null,null,null);
            box.addView(phone);
        }
        if(settings||count==0)note("En Familia, abre Contactos para añadir nombres, teléfonos y fotos. Para vídeo, añade una clave por persona. Si ya tiene vídeo, pulsa Editar y Asociar contacto.");
        if(settings)box.addView(button(this,"Cerrar ajustes",BLUE,()->{settings=false;render();}));
        else
        box.addView(button(this,ELDER?"Volver al inicio":"Volver",BLUE,()->{startActivity(new Intent(this,HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));finish();}));
        if(ready&&count>0)CallBell.ensure(this);
        if(!settings&&count>0){
            if(!getSystemService(NotificationManager.class).areNotificationsEnabled()||prefs(this).getBoolean("paused",false))
                note("No recibirás llamadas. Revisa los ajustes.");
            if(ready)templates();
            return;
        }
        box.addView(button(this,"Probar el timbre",BLUE,()->{
            Toast.makeText(this,"Prueba en 6 segundos. Puedes apagar la pantalla.",1).show();
            CallBell.ui.postDelayed(()->{if(!isFinishing()&&!isDestroyed()&&!CallBell.busy())try{
                startActivity(new Intent(this,RingScreen.class).putExtra("sample",true));
            }catch(RuntimeException ignored){}},6000);
        }));
        if(!ready)return;
        if(count==0)templates();
        if(count>0){
            NotificationManager m=getSystemService(NotificationManager.class);
            if(!m.areNotificationsEnabled())box.addView(button(this,"Activar avisos",BLUE,()->{
                if(Build.VERSION.SDK_INT>=33&&!shouldShowRequestPermissionRationale("android.permission.POST_NOTIFICATIONS")&&!prefs(this).getBoolean("asked",false)){
                    prefs(this).edit().putBoolean("asked",true).apply();
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},7);
                }else settings("android.settings.APP_NOTIFICATION_SETTINGS");
            }));
            else {
                CallBell.ensure(this);
                NotificationChannel ch=m.getNotificationChannel(CallBell.RING);
                if(ch!=null&&ch.getImportance()<4)box.addView(button(this,"Activar timbre",BLUE,()->settings("android.settings.CHANNEL_NOTIFICATION_SETTINGS")));
                if(Build.VERSION.SDK_INT>=34&&!m.canUseFullScreenIntent())
                    box.addView(button(this,"Permitir llamada a pantalla completa",BLUE,()->settings("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT")));
                note("El aviso de disponibilidad permite recibir llamadas con la pantalla apagada.");
                boolean off=prefs(this).getBoolean("paused",false);
                box.addView(button(this,off?"Recibir llamadas":"Pausar recepción",BLUE,()->{
                    Runnable change=()->{prefs(this).edit().putBoolean("paused",!off).apply();CallBell.ensure(this);render();};
                    if(off)change.run();else new AlertDialog.Builder(this).setMessage("¿Dejar de recibir videollamadas y avisos de ayuda?")
                        .setNegativeButton("Cancelar",null).setPositiveButton("Pausar",(d,i)->change.run()).show();
                }));
            }
        }
        if(count==0)note(ELDER?"En el otro móvil abre Familia, Teléfono y Videollamadas. Crea una clave diferente para cada persona.":"Genera una clave aquí. Escríbela junto a tu nombre en el móvil del mayor. No compartas la misma clave entre familiares.");
        if(settings)box.addView(button(this,ELDER?"Añadir familiar":"Crear mi clave",GREEN,this::add));

    }
    void templates(){
        boolean title=false;
        for(AbueloStore.ContactItem c:AbueloStore.contacts(this)){
            if(!c.phone.trim().isEmpty())continue;
            if(!title){note("Sin número ni llamada directa. Toca para añadir vídeo con una clave personal.");title=true;}
            TextView t=button(this,"Configurar · "+c.name,0xffdae9f4,()->add(c.name));
            t.setTextColor(INK);
            t.setCompoundDrawables(Ui.avatarDrawableForName(this,c.name,c.photoPath,c.initials(),c.colorHex,58),null,null,null);
            box.addView(t);
        }
    }
    void note(String s){box.addView(text(this,s,18,INK));}
    void settings(String action){
        try{
            Intent i=new Intent(action).putExtra("android.provider.extra.APP_PACKAGE",getPackageName()).putExtra("android.provider.extra.CHANNEL_ID",CallBell.RING);
            if(action.contains("FULL_SCREEN"))i.setData(android.net.Uri.parse("package:"+getPackageName()));
            startActivity(i);
        }catch(Exception e){note("Revisa los permisos en Ajustes de Android.");}
    }
    void link(Line l,AbueloStore.ContactItem c){
        try{
            if(find(this,l.id)==null)return;
            String key="line."+l.id;
            org.json.JSONObject o=new org.json.JSONObject(prefs(this).getString(key,""));
            if(c==null)o.remove("contact");
            else{
                for(Line old:all(this))if(!old.id.equals(l.id)&&old.matches(c)){note("Este contacto ya tiene vídeo.");return;}
                o.put("contact",hash(l.secret,"contact/"+c.id+"/"+c.phone));
            }
            prefs(this).edit().putString(key,o.toString()).apply();render();
        }catch(Exception e){note("No se pudo guardar");}
    }
    void associate(Line l){
        java.util.List<AbueloStore.ContactItem> items=AbueloStore.contacts(this);
        items.removeIf(c->c.phone.trim().isEmpty());
        if(items.isEmpty()){note("Añade primero su nombre y teléfono en Contactos de Familia.");return;}
        String[] labels=new String[items.size()];
        for(int k=0;k<items.size();k++)labels[k]=items.get(k).name+" · "+items.get(k).phone;
        new AlertDialog.Builder(this).setTitle("¿De quién es la línea "+l.name+"?").setItems(labels,(d,i)->{
            AbueloStore.ContactItem c=items.get(i);
            new AlertDialog.Builder(this).setTitle("Comprueba los dos móviles").setMessage("¿Has comprobado que "+labels[i]+" usa el vídeo de "+l.name+"? En Inicio se usará la tarjeta de vídeo. Su teléfono seguirá en Llamar.").setPositiveButton("Sí, asociar",(x,j)->link(l,c)).setNegativeButton("Cancelar",null).show();
        }).setNegativeButton("Cancelar",null).show();
    }
    void rename(Line l){
        EditText name=new EditText(this);name.setSingleLine();name.setText(l.name);
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Cambiar nombre en este móvil").setView(name).setPositiveButton("Guardar",null).setNegativeButton("Cancelar",null).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.setOnShowListener(x->dialog.getButton(-1).setOnClickListener(v->{
            String alias=name.getText().toString().trim();
            if(alias.isEmpty()){name.setError("Escribe un nombre");return;}
            for(Line old:all(this))if(old.owner.equals(owner)&&!old.id.equals(l.id)&&alias.equalsIgnoreCase(old.name)){name.setError("Usa otro nombre");return;}
            try{
                if(find(this,l.id)==null)throw new IllegalStateException();
                String key="line."+l.id;
                org.json.JSONObject o=new org.json.JSONObject(prefs(this).getString(key,""));
                prefs(this).edit().putString(key,o.put("name",alias).toString()).apply();
                dialog.dismiss();render();
            }catch(Exception ex){name.setError("No se pudo guardar");}
        }));dialog.show();
    }
    void manage(Line l){
        new AlertDialog.Builder(this).setTitle(l.name).setItems(new String[]{"Elegir foto","Cambiar nombre","Asociar contacto de teléfono","Separar contacto de teléfono","Elegir símbolo","Eliminar vínculo"},(d,i)->{
            if(i==1){rename(l);return;}
            if(i==2){associate(l);return;}
            if(i==3){link(l,null);return;}
            if(i==4){
                String[] choices={"Hijos","Nietos","Casa","Usar foto o inicial"};
                new AlertDialog.Builder(this).setTitle("Símbolo para "+l.name).setItems(choices,(x,k)->{
                    prefs(this).edit().putString("symbol."+l.id,k==3?"":choices[k]).apply();render();
                }).show();return;
            }
            if(i==0){
                editing=l.id;
                try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),9);}
                catch(Exception e){note("No hay selector de fotos disponible.");}
            }else new AlertDialog.Builder(this).setMessage("¿Desvincular a "+l.name+" de las videollamadas?").setNegativeButton("Cancelar",null)
                .setPositiveButton("Desvincular",(v,j)->{
                    prefs(this).edit().remove("line."+l.id).remove("symbol."+l.id).apply();deleteFile(l.id+".jpg");
                    HelpDesk.clear(this,l.id); CallBell.ensure(this);render();
                }).show();
        }).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=9||result!=RESULT_OK||editing==null||find(this,editing)==null||data==null||data.getData()==null||!"content".equals(data.getData().getScheme()))return;
        try{
            BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
            try(java.io.InputStream in=getContentResolver().openInputStream(data.getData())){BitmapFactory.decodeStream(in,null,opt);}
            if(opt.outWidth<=0||opt.outHeight<=0||opt.outWidth>30000||opt.outHeight>30000)throw new java.io.IOException();
            opt.inJustDecodeBounds=false;opt.inSampleSize=1;
            while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>512)opt.inSampleSize*=2;
            Bitmap bitmap;
            try(java.io.InputStream in=getContentResolver().openInputStream(data.getData())){bitmap=BitmapFactory.decodeStream(in,null,opt);}
            if(bitmap!=null)try(java.io.OutputStream out=openFileOutput(editing+".jpg",0)){if(bitmap.compress(Bitmap.CompressFormat.JPEG,90,out))prefs(this).edit().remove("symbol."+editing).apply();}
        }catch(Exception e){Toast.makeText(this,"No se pudo abrir la foto.",1).show();}
        editing=null;
    }
    void add(){add("");}
    void add(String suggested){
        LinearLayout form=new LinearLayout(this);form.setOrientation(1);int p=dp(this,18);form.setPadding(p,p,p,p);
        EditText name=new EditText(this);name.setHint("Nombre o apodo único");name.setText(suggested);name.setSingleLine();name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
        EditText token=new EditText(this);token.setHint("Clave de 24 caracteres");token.setInputType(0x81091);token.setTransformationMethod(null);token.setImportantForAutofill(8);
        form.addView(name);form.addView(token);
        if(!ELDER){name.setText("");token.setText(token().replaceAll("(.{4})(?!$)","$1 "));token.setEnabled(false);token.setTransformationMethod(null);token.setTextColor(INK);token.setTextSize(23);}
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(ELDER?"Vincular foto":"Anota esta clave ahora").setView(form).setNegativeButton("Cancelar",null).setPositiveButton("Guardar",null).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.setOnShowListener(x->dialog.getButton(-1).setOnClickListener(v->{
            String value=token.getText().toString().toUpperCase(java.util.Locale.ROOT).replaceAll("[ -]","");
            if(!save(this,owner,name.getText().toString(),value)){name.setError("Revisa el nombre, la clave y si ya está guardado.");return;}
            dialog.dismiss();settings=true;render();
            if(Build.VERSION.SDK_INT>=33&&!getSystemService(NotificationManager.class).areNotificationsEnabled()
                &&!prefs(this).getBoolean("asked",false)){
                prefs(this).edit().putBoolean("asked",true).apply();
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},7);
            }
        }));dialog.show();
    }
}
