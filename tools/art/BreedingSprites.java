/* Original 16 px crop art. Generate from the project root with java tools/art/BreedingSprites.java.
 * Generated sprites licensed CC BY-SA 4.0. */
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

class BreedingSprites {
    static final int INK=0x283338, ROOT=0x344627, STEM=0x507733, GREEN=0x78a944, SUN=0xb9d768,
            HONEY=0xe48626, GOLD=0xffc547, IVORY=0xfff2b2, WHITE=0xfffaf0, CLOUD=0xd5dfdd,
            SHADE=0x859ba2, RED=0xba3c36, CORAL=0xff7850, TEAL=0x2d8c87, BLUE=0x83e3c4;
    final BufferedImage im=new BufferedImage(16,16,BufferedImage.TYPE_INT_ARGB);
    void dot(int x,int y,int color){
        if(x>=0&&x<16&&y>=0&&y<16)im.setRGB(x,y,0xff000000|color);
    }
    void row(int x,int y,int... colors){
        for(int i=0;i<colors.length;i++)if(colors[i]!=0)dot(x+i,y,colors[i]);
    }
    void line(int x,int y,int dx,int dy,int length,int color){
        for(int i=0;i<length;i++)dot(x+i*dx,y+i*dy,color);
    }
    void leaf(int x,int y,int side,int size){
        for(int i=0;i<size;i++){
            dot(x+side*i,y-i/2,STEM);
            dot(x+side*i,y-i/2-1,GREEN);
            if(i>1)dot(x+side*i,y-i/2-2,SUN);
        }
    }
    void puff(int x,int y){
        row(x-1,y-2,CLOUD,WHITE,WHITE);
        row(x-2,y-1,CLOUD,WHITE,WHITE,WHITE,CLOUD);
        row(x-2,y,SHADE,CLOUD,WHITE,CLOUD,SHADE);
        row(x-1,y+1,SHADE,CLOUD,SHADE);
    }
    void bell(int x,int y,boolean alert){
        int dark=alert?RED:TEAL,mid=alert?CORAL:BLUE,lit=alert?GOLD:IVORY;
        row(x-1,y-2,dark,mid,dark);
        row(x-2,y-1,dark,lit,mid,mid,dark);
        row(x-2,y,dark,mid,mid,dark,dark);
        row(x-3,y+1,dark,mid,lit,mid,mid,dark,dark);
        row(x-1,y+2,INK,GOLD,INK);
    }
    void plant(String name,int stage,boolean alert){
        int top=13-3*stage;
        line(7,15,0,-1,16-top,ROOT);
        line(8,15,0,-1,16-top,GREEN);
        leaf(7,15,-1,3+stage);
        leaf(8,14,1,3+stage);
        if(stage==0)return;
        leaf(7,top+2,-1,3+stage/2);
        if(stage>=2)leaf(8,top+4,1,5);
        if(stage<3){
            row(7,top-1,STEM,SUN);if(stage==2)row(7,top-2,SUN,IVORY);return;
        }
        switch(name){
            case "resin_grass" -> {
                for(int x:new int[]{4,8,11}){
                    int y=x==8?1:4;
                    line(x,y,0,1,13-y,STEM);line(x+1,y,0,1,11-y,GREEN);
                    for(int i=0;i<3;i++){
                        row(x-1,y+2*i,HONEY,GOLD,IVORY);
                        row(x,y+2*i+1,GOLD,HONEY);
                    }
                }
            }
            case "filter_cotton" -> {puff(4,7);puff(11,6);puff(7,3);}
            case "drought_flower" -> {
                if(alert){
                    row(6,3,HONEY,GOLD,HONEY,RED);
                    row(5,4,RED,HONEY,GOLD,CORAL,RED,INK);
                    row(6,5,RED,CORAL,HONEY,RED);dot(10,6,RED);
                    line(11,7,0,1,2,CORAL);
                }else{
                    for(int i=0;i<8;i++){
                        double angle=i*Math.PI/4;
                        int x=8+(int)Math.round(3*Math.cos(angle)),y=4+(int)Math.round(3*Math.sin(angle));
                        row(x-1,y,HONEY,GOLD,IVORY);row(x-1,y+1,HONEY,GOLD,HONEY);
                    }
                    row(7,3,RED,CORAL,RED);row(6,4,RED,INK,IVORY,INK,RED);row(7,5,RED,INK,RED);
                }
            }
            case "field_bell" -> {
                row(5,2,STEM,GREEN,SUN,GREEN,STEM,ROOT);
                row(4,3,GREEN,STEM,0,ROOT,0,0,GREEN,STEM);
                line(11,3,0,1,3,STEM);bell(4,5,alert);bell(11,7,alert);
            }
        }
    }
    void item(String name){
        switch(name){
            case "resin_fiber" -> {
                for(int i=0;i<3;i++){
                    int x=1+i*2,y=11+i;
                    line(x,y,1,-1,10,ROOT);line(x,y-1,1,-1,10,GOLD);line(x+1,y,1,-1,9,HONEY);
                    dot(x+8,y-9,IVORY);
                }
                line(5,6,1,1,5,STEM);line(6,6,1,1,5,SUN);
            }
            case "cotton_tuft" -> {leaf(8,14,-1,6);leaf(8,14,1,6);puff(5,8);puff(11,8);puff(8,5);puff(8,10);}
            case "insulation_tape" -> {
                for(int y=6;y<=11;y++)row(2,y,INK,ROOT,HONEY,0x99532c,INK,ROOT,INK,ROOT,INK,HONEY,0x885035,INK);
                row(3,12,INK,ROOT,HONEY,0x99532c,INK,ROOT,HONEY,ROOT,INK,INK);
                row(4,3,INK,INK,INK,INK,INK,INK,INK,INK);
                row(3,4,INK,HONEY,GOLD,IVORY,GOLD,GOLD,GOLD,HONEY,HONEY,INK);
                row(2,5,INK,HONEY,GOLD,INK,ROOT,INK,INK,INK,INK,GOLD,HONEY,INK);
                row(3,6,HONEY,GOLD,IVORY,GOLD,GOLD,GOLD,GOLD,HONEY,HONEY,HONEY);
                line(11,9,1,1,4,GOLD);line(11,10,1,1,4,HONEY);
            }
            case "wash_filter" -> {
                for(int i=2;i<14;i++)row(4,i,INK,SHADE,CLOUD,WHITE,CLOUD,SHADE,SHADE,INK);
                for(int i:new int[]{2,12}){row(3,i,INK,TEAL,BLUE,BLUE,BLUE,TEAL,TEAL,TEAL,TEAL,INK);line(4,i+1,1,0,8,INK);}
                for(int i=5;i<11;i+=2)line(5,i,1,0,6,SHADE);
            }
            case "potent_pollen" -> {
                for(int i=0;i<5;i++){
                    int x=2+i*2,y=10-(i%2)*2;
                    for(int j=0;j<3;j++)row(x,y+j,0x622e66,0xbb5a9d,0xf28db9,0x813b80);
                    row(x+1,y-1,GOLD,IVORY);row(x,y+3,INK,0x682d76,0x682d76);
                }
                row(4,4,GOLD,IVORY);dot(10,3,GOLD);dot(7,6,CORAL);
            }
            case "miners_ration" -> {
                for(int i=5;i<13;i++)row(2,i,INK,HONEY,GOLD,IVORY,GOLD,ROOT,STEM,GREEN,ROOT,HONEY,HONEY,INK);
                row(3,4,INK,GOLD,IVORY,IVORY,STEM,SUN,GREEN,GOLD,HONEY,INK);
                line(2,8,1,0,12,WHITE);line(2,9,1,0,12,SHADE);line(3,13,1,0,10,INK);
            }
        }
    }
    void variant(String name) {
        switch(name) {
            case "diareed","sticky_reed" -> {
                boolean resin=name.equals("sticky_reed");
                for(int x:new int[]{3,7,11}){
                    int y=x==7?1:4;
                    int dark=resin?ROOT:TEAL,light=resin?SUN:BLUE;
                    for(int i=y;i<16;i++){
                        if(resin)row(x-1,i,dark,STEM,light,STEM);
                        else row(x,i,dark,light);
                        if(i%4==0)row(x-1,i,dark,light,light);
                    }
                    if(resin){
                        row(x-1,y+2,HONEY,IVORY,GOLD);
                        row(x-1,y+3,HONEY,GOLD,HONEY);
                        dot(x,y+4,HONEY);
                    }else{
                        row(x-1,y-1,BLUE,WHITE,TEAL);
                        row(x-1,y,WHITE,BLUE,WHITE);
                        dot(x+2,y+1,BLUE);dot(x+1,y+2,WHITE);
                    }
                }
            }
            case "cyazint" -> {
                for(int x:new int[]{4,8,12}){
                    int y=x==8?3:6;
                    line(x,y,0,1,16-y,STEM);leaf(x,14,x>8?1:-1,3);
                    row(x-1,y-2,0xdb51b7,0xff95db,0x9c307f);
                    row(x-2,y-1,0x9c307f,0xdb51b7,0xff95db,0xdb51b7,0x9c307f);
                    row(x-2,y,0xdb51b7,0xff95db,GOLD,0xff95db,0xdb51b7);
                    row(x-1,y+1,0x9c307f,0xdb51b7,0x9c307f);
                }
            }
            case "creeper_weed" -> {
                for(int i=0;i<5;i++){
                    row(5,14-2*i,ROOT,STEM,GREEN,SUN,STEM,ROOT);
                    row(6,13-2*i,ROOT,STEM,GREEN,ROOT);
                }
                line(7,1,0,1,5,RED);line(8,1,0,1,5,CORAL);
                row(7,7,RED,CORAL);
            }
            default -> {
                int paint=name.equals("main_parent")?GOLD:name.equals("pollen_parent")?BLUE:SUN;
                for(int i=0;i<16;i++){
                    line(0,i,1,0,16,i<2||i>=14?0x563f30:0x966239);
                    if(i>=2&&i<14)line(2,i,1,0,12,paint);
                }
                if(name.equals("seed_mother")){
                    line(7,6,0,1,6,ROOT);line(8,6,0,1,6,ROOT);
                    row(4,5,ROOT,ROOT,ROOT,0,0,ROOT,ROOT,ROOT);
                    row(5,6,ROOT,ROOT,ROOT,ROOT,ROOT,ROOT);
                }else for(int x:name.equals("main_parent")?new int[]{7}:new int[]{5,9}){
                    line(x,4,0,1,8,INK);line(x+1,4,0,1,8,INK);
                }
            }
        }
    }
    void save(String name)throws Exception{
        Path path=Path.of("assets/mhera/textures/"+name+".png");Files.createDirectories(path.getParent());
        ImageIO.write(im,"png",path.toFile());
    }
    public static void main(String[] args)throws Exception{
        for(String name:new String[]{"diareed","sticky_reed","cyazint","creeper_weed","main_parent","pollen_parent","seed_mother"}){
            var sprite=new BreedingSprites();sprite.variant(name);
            sprite.save("blocks/crop/"+name+(name.endsWith("parent")||name.equals("seed_mother")?"":"_special"));
        }
        for(String name:new String[]{"field_bell","drought_flower","resin_grass","filter_cotton"}){
            for(int i=0;i<(name.equals("field_bell")||name.equals("drought_flower")?5:4);i++){
                var sprite=new BreedingSprites();sprite.plant(name,Math.min(i,3),i==4);
                sprite.save("blocks/crop/"+name+"_"+(i==4?"alert":i));
            }
        }
        for(String name:new String[]{"resin_fiber","cotton_tuft","wash_filter","insulation_tape","potent_pollen","miners_ration"}){
            var sprite=new BreedingSprites();sprite.item(name);sprite.save("items/crop/"+name);
        }
    }
}
