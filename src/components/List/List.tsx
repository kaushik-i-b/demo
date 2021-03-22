import React, { useState, useEffect } from 'react';
import { userService } from '../../services/model';

function List() {
    const [users, setUsers] = useState(null);

    useEffect(() => {

        userService.getAll().then(x =>{
            setUsers(x); console.log(x)
        });

    }, []);

    function deleteUser(id:any) {
        // setUsers(users.map(x => {
        //     if (x.id === id) { x.isDeleting = true; }
        //     return x;
        // }));
        // userService.delete(id).then(() => {
        //     setUsers(users => users.filter(x => x.id !== id));
        // });
    }

    function refreshUser() {
        userService.getAll().then(x =>{setUsers(x); console.log(x)});
    }
    function resetUser(tenantId:string) {
        userService.reset(tenantId).then(()=> refreshUser());
    }

    return (
        <div>

            <table className="ms-Table">
                <thead>
                <tr>
                    <th style={{ width: '30%' }}>TenantId</th>
                    <th style={{ width: '10%' }}>Customer</th>
                    <th style={{ width: '10%' }}>Status</th>
                    <th style={{ width: '10%' }}>Created On</th>
                    <th style={{ width: '20%' }}></th>
                </tr>
                </thead>
                <tbody>
                { users === null &&
                <div className="spinner-border text-info spinner-table" role="status">
                    <span className="sr-only">Loading...</span>
                </div>
                }
                {/*{users && users.map(user =>*/}

                {/*    <tr key={user.id}>*/}

                {/*        <td> {user.tenantId}</td>*/}

                {/*        <td>{user.name}</td>*/}

                {/*        <td><b>{user.demoTenant.status ===0 ? 'Inprogress': (user.demoTenant.status === 1)? 'Completed':(user.demoTenant.status === 2)? 'Reset InProgress':(user.demoTenant.status === 3)? 'Reset Completed':(user.demoTenant.status === 4)? 'Failed':'Reset Failed'}</b>  </td>*/}

                {/*        <td><b>{new Intl.DateTimeFormat('en-GB', { dateStyle: 'medium'}).format(user.createdAt*1000)}</b> </td>*/}
                {/*        <td style={{ whiteSpace: 'nowrap' }}>*/}
                {/*            <button onClick={()=>resetUser(user.tenantId)} className= {(user.demoTenant.status === 0)? "ms-Button ms-Button--small ms-Button--primary mr-1 is-disabled": "ms-Button ms-Button--small ms-Button--primary mr-1" }><span className="ms-Button-label">Reset Tenant</span></button>*/}
                {/*            <button  className= "ms-Button ms-Button--small ms-Button--primary mr-1" onClick ={() => refreshUser()}><span className="ms-Button-label">Refresh Data</span></button>*/}
                {/*        </td>*/}
                {/*    </tr>*/}
                {/*)}*/}

                {/*{users && !users.length &&*/}
                {/*// <Redirect to={`${path}/add`}></Redirect>*/}
                {/*}*/}


                </tbody>
            </table>
        </div>
    );
}

export { List };